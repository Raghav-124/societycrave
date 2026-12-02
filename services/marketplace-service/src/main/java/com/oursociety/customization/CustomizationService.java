package com.oursociety.customization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oursociety.chef.ChefService;
import com.oursociety.identity.IdentityClient;
import com.oursociety.listing.Listing;
import com.oursociety.listing.ListingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Validates all customization choices against current chef-owned listing configuration before pricing an order. */
@Service
public class CustomizationService {
    private final JdbcTemplate jdbc;
    private final ListingRepository listings;
    private final ChefService chefs;
    private final IdentityClient identity;
    private final ObjectMapper mapper;

    public CustomizationService(JdbcTemplate jdbc,ListingRepository listings,ChefService chefs,IdentityClient identity,ObjectMapper mapper){
        this.jdbc=jdbc;this.listings=listings;this.chefs=chefs;this.identity=identity;this.mapper=mapper;
    }

    @Transactional
    public List<GroupView> save(UUID userId,UUID listingId,List<GroupInput> input){
        Listing listing=ownedListing(userId,listingId);
        if(input==null||input.size()>20) bad("A listing can have at most 20 customization groups");
        jdbc.update("DELETE FROM societycrave_customization_groups WHERE listing_id=?",listingId.toString());
        List<GroupView> saved=new ArrayList<>();
        for(int i=0;i<input.size();i++){
            GroupInput group=input.get(i); String name=clean(group.name(),120,"Group name");
            List<OptionInput> options=group.options()==null?List.of():group.options();
            int maximum=group.allowsMultiple()?group.maxSelections():1;
            int minimum=group.required()?Math.max(1,group.minSelections()):0;
            if(options.isEmpty()||options.size()>40||minimum>maximum||maximum>options.size()) bad("Customization selection limits are invalid");
            UUID groupId=UUID.randomUUID();
            jdbc.update("INSERT INTO societycrave_customization_groups(id,listing_id,name,required,min_selections,max_selections,allows_multiple,sort_order) VALUES(?,?,?,?,?,?,?,?)",
                groupId.toString(),listingId.toString(),name,group.required(),minimum,maximum,group.allowsMultiple(),i);
            List<OptionView> savedOptions=new ArrayList<>();
            for(int j=0;j<options.size();j++){
                OptionInput option=options.get(j); int adjustment=option.priceAdjustmentPaise();
                if(adjustment<0||adjustment>Integer.MAX_VALUE-listing.getPricePaise()) bad("Customization price adjustment is invalid");
                UUID optionId=UUID.randomUUID();
                jdbc.update("INSERT INTO societycrave_customization_options(id,group_id,label,price_adjustment_paise,sort_order) VALUES(?,?,?,?,?)",
                    optionId.toString(),groupId.toString(),clean(option.label(),120,"Option label"),adjustment,j);
                savedOptions.add(new OptionView(optionId,option.label().trim(),adjustment));
            }
            saved.add(new GroupView(groupId,name,group.required(),minimum,maximum,group.allowsMultiple(),savedOptions));
        }
        return List.copyOf(saved);
    }

    @Transactional(readOnly=true)
    public List<GroupView> get(UUID userId,UUID listingId){
        Listing listing=listings.findById(listingId).orElseThrow(()->notFound());
        identity.requireActiveMembership(userId,listing.getSocietyId());
        return readGroups(listingId);
    }

    @Transactional(readOnly=true)
    public Quote quote(UUID userId,Listing listing,List<UUID> selectedOptionIds,String specialInstructions){
        identity.requireActiveMembership(userId,listing.getSocietyId());
        List<GroupView> groups=readGroups(listing.getId());
        List<UUID> selection=selectedOptionIds==null?List.of():selectedOptionIds;
        if(selection.size()>100||new HashSet<>(selection).size()!=selection.size()) bad("Customization selections are invalid");
        int unitPrice=listing.getPricePaise();
        List<SnapshotOption> snapshot=new ArrayList<>();
        HashSet<UUID> recognized=new HashSet<>();
        for(GroupView group:groups){
            List<OptionView> chosen=group.options().stream().filter(option->selection.contains(option.id())).toList();
            if(chosen.size()<group.minSelections()||chosen.size()>group.maxSelections()) bad("Complete the selections for "+group.name());
            for(OptionView option:chosen){
                recognized.add(option.id());
                try{unitPrice=Math.addExact(unitPrice,option.priceAdjustmentPaise());}catch(ArithmeticException overflow){bad("Order price exceeds the supported limit");}
                snapshot.add(new SnapshotOption(group.name(),option.label(),option.priceAdjustmentPaise()));
            }
        }
        if(recognized.size()!=selection.size()) bad("One or more selected customization options are unavailable");
        String instructions=optionalClean(specialInstructions,1000);
        try{return new Quote(unitPrice,mapper.writeValueAsString(snapshot),instructions);}
        catch(JsonProcessingException impossible){throw new IllegalStateException("Could not preserve order customization snapshot",impossible);}
    }

    private List<GroupView> readGroups(UUID listingId){
        List<GroupView> groups=jdbc.query("SELECT id,name,required,min_selections,max_selections,allows_multiple FROM societycrave_customization_groups WHERE listing_id=? ORDER BY sort_order,id",
            (rs,n)->new GroupView(UUID.fromString(rs.getString("id")),rs.getString("name"),rs.getBoolean("required"),rs.getInt("min_selections"),rs.getInt("max_selections"),rs.getBoolean("allows_multiple"),
                jdbc.query("SELECT id,label,price_adjustment_paise FROM societycrave_customization_options WHERE group_id=? AND active=true ORDER BY sort_order,id",
                    (option,row)->new OptionView(UUID.fromString(option.getString("id")),option.getString("label"),option.getInt("price_adjustment_paise")),rs.getString("id"))),listingId.toString());
        return List.copyOf(groups);
    }

    private Listing ownedListing(UUID userId,UUID listingId){
        var chef=chefs.requireOwnedActiveChef(userId);
        Listing listing=listings.findByIdForUpdate(listingId).orElseThrow(()->notFound());
        if(!listing.getChef().getId().equals(chef.getId())) notFound();
        return listing;
    }
    private static String clean(String value,int max,String label){if(value==null||value.isBlank()||value.trim().length()>max)bad(label+" is required and must be at most "+max+" characters");return value.trim();}
    private static String optionalClean(String value,int max){if(value==null||value.isBlank())return null;if(value.trim().length()>max||value.codePoints().anyMatch(Character::isISOControl))bad("Special instructions are invalid or too long");return value.trim();}
    private static void bad(String message){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
    private static ResponseStatusException notFound(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Listing not found");}

    public record GroupInput(String name,boolean required,int minSelections,int maxSelections,boolean allowsMultiple,List<OptionInput> options){}
    public record OptionInput(String label,int priceAdjustmentPaise){}
    public record GroupView(UUID id,String name,boolean required,int minSelections,int maxSelections,boolean allowsMultiple,List<OptionView> options){}
    public record OptionView(UUID id,String label,int priceAdjustmentPaise){}
    public record Quote(int unitPricePaise,String snapshot,String specialInstructions){}
    private record SnapshotOption(String group,String option,int priceAdjustmentPaise){}
}
