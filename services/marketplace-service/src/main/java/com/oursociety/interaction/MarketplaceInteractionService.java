package com.oursociety.interaction;

import com.oursociety.chef.Chef;
import com.oursociety.chef.ChefRepository;
import com.oursociety.chef.ChefService;
import com.oursociety.identity.IdentityClient;
import com.oursociety.listing.Listing;
import com.oursociety.listing.ListingRepository;
import com.oursociety.order.FoodOrder;
import com.oursociety.order.FoodOrderRepository;
import com.oursociety.payment.PaymentService;
import com.oursociety.security.CurrentUserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/** Enforces participant ownership for order chat and exposes bounded, recipient-scoped marketplace interactions. */
@Service
public class MarketplaceInteractionService {
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_OTP_ATTEMPTS = 5;
    private final JdbcTemplate jdbc;
    private final FoodOrderRepository orders;
    private final ChefService chefs;
    private final ChefRepository chefRepository;
    private final ListingRepository listings;
    private final IdentityClient identity;
    private final PaymentService payments;
    private final NotificationService notifications;
    private final byte[] otpKey;
    private final SecureRandom random = new SecureRandom();

    public MarketplaceInteractionService(JdbcTemplate jdbc, FoodOrderRepository orders, ChefService chefs,
            ChefRepository chefRepository, ListingRepository listings, IdentityClient identity,
            PaymentService payments, NotificationService notifications,
            @Value("${spring.security.oauth2.resourceserver.jwt.secret-key-value}") String otpSecret) {
        this.jdbc = jdbc;
        this.orders = orders;
        this.chefs = chefs;
        this.chefRepository = chefRepository;
        this.listings = listings;
        this.identity = identity;
        this.payments = payments;
        this.notifications = notifications;
        this.otpKey = otpSecret.getBytes(StandardCharsets.UTF_8);
    }

    @Transactional
    public MessageView sendMessage(UUID userId, UUID orderId, String rawBody) {
        FoodOrder order = participantOrder(userId, orderId);
        String body = clean(rawBody, 2000, "Message");
        Instant now = Instant.now();
        UUID messageId = UUID.randomUUID();
        jdbc.update("INSERT INTO societycrave_chat_messages(id,order_id,sender_user_id,body,created_at) VALUES(?,?,?,?,?)",
            messageId.toString(), orderId.toString(), userId.toString(), body, now);
        UUID recipient = order.getResidentUserId().equals(userId) ? order.getChef().getUserId() : order.getResidentUserId();
        notifications.create(recipient, "chat:" + messageId, "CHAT_MESSAGE", "New order message",
            "You have a new message about " + order.getListingTitleSnapshot(), "ORDER", orderId);
        return new MessageView(messageId, orderId, userId, body, now, null);
    }

    @Transactional
    public PageResult<MessageView> messages(UUID userId, UUID orderId, int page, int size) {
        FoodOrder order = participantOrder(userId, orderId);
        PageRequest request = page(page, size);
        jdbc.update("UPDATE societycrave_chat_messages SET read_at=? WHERE order_id=? AND sender_user_id<>? AND read_at IS NULL",
            Instant.now(), orderId.toString(), userId.toString());
        Long total = jdbc.queryForObject("SELECT count(*) FROM societycrave_chat_messages WHERE order_id=?",
            Long.class, orderId.toString());
        List<MessageView> values = jdbc.query("""
            SELECT id,order_id,sender_user_id,body,created_at,read_at FROM societycrave_chat_messages
            WHERE order_id=? ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?
            """, (rs, row) -> new MessageView(uuid(rs, "id"), uuid(rs, "order_id"), uuid(rs, "sender_user_id"),
                rs.getString("body"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("read_at") == null ? null : rs.getTimestamp("read_at").toInstant()),
            orderId.toString(), request.size(), request.offset());
        java.util.Collections.reverse(values);
        return new PageResult<>(values, page, size, total == null ? 0 : total);
    }

    /** Admin review is limited to chat attached to an identified complaint and does not mark messages read. */
    @Transactional(readOnly = true)
    public PageResult<MessageView> complaintMessages(UUID orderId, int page, int size) {
        PageRequest request = page(page, size);
        Long total = jdbc.queryForObject("SELECT count(*) FROM societycrave_chat_messages WHERE order_id=?", Long.class, orderId.toString());
        List<MessageView> values = jdbc.query("""
            SELECT id,order_id,sender_user_id,body,created_at,read_at FROM societycrave_chat_messages
            WHERE order_id=? ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?
            """, (rs, row) -> new MessageView(uuid(rs, "id"), uuid(rs, "order_id"), uuid(rs, "sender_user_id"),
                rs.getString("body"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("read_at") == null ? null : rs.getTimestamp("read_at").toInstant()),
            orderId.toString(), request.size(), request.offset());
        java.util.Collections.reverse(values);
        return new PageResult<>(values, page, size, total == null ? 0 : total);
    }

    @Transactional(readOnly = true)
    public List<ConversationView> conversations(UUID userId) {
        List<FoodOrder> own = orders.findAllByResidentUserIdOrderByCreatedAtDesc(userId);
        Chef chef = chefRepository.findByUserId(userId).orElse(null);
        List<FoodOrder> received = chef == null ? List.of() : orders.findAllByChefOrderByCreatedAtDesc(chef);
        java.util.LinkedHashMap<UUID, FoodOrder> all = new java.util.LinkedHashMap<>();
        own.forEach(order -> all.put(order.getId(), order));
        received.forEach(order -> all.put(order.getId(), order));
        return all.values().stream().map(order -> {
            identity.requireActiveMembership(userId, order.getSocietyId());
            UUID other = order.getResidentUserId().equals(userId) ? order.getChef().getUserId() : order.getResidentUserId();
            Integer unread = jdbc.queryForObject("SELECT count(*) FROM societycrave_chat_messages WHERE order_id=? AND sender_user_id<>? AND read_at IS NULL",
                Integer.class, order.getId().toString(), userId.toString());
            java.sql.Timestamp last = jdbc.query("SELECT max(created_at) AS latest FROM societycrave_chat_messages WHERE order_id=?",
                rs -> rs.next() ? rs.getTimestamp("latest") : null, order.getId().toString());
            return new ConversationView(order.getId(), order.getListingTitleSnapshot(), order.getStatus().name(),
                order.getChefDisplayNameSnapshot(), other, unread == null ? 0 : unread,
                last == null ? null : last.toInstant());
        }).toList();
    }

    @Transactional(readOnly = true)
    public PageResult<NotificationView> notifications(UUID userId, int page, int size) {
        PageRequest request = page(page, size);
        Long total = jdbc.queryForObject("SELECT count(*) FROM societycrave_notifications WHERE recipient_user_id=?",
            Long.class, userId.toString());
        List<NotificationView> values = jdbc.query("""
            SELECT id,event_type,title,message,resource_type,resource_id,created_at,read_at
            FROM societycrave_notifications WHERE recipient_user_id=?
            ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?
            """, (rs, row) -> notification(rs), userId.toString(), request.size(), request.offset());
        return new PageResult<>(values, page, size, total == null ? 0 : total);
    }

    @Transactional(readOnly = true)
    public int unreadNotifications(UUID userId) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM societycrave_notifications WHERE recipient_user_id=? AND read_at IS NULL",
            Integer.class, userId.toString());
        return count == null ? 0 : count;
    }

    @Transactional
    public void markNotificationRead(UUID userId, UUID id) {
        int changed = jdbc.update("UPDATE societycrave_notifications SET read_at=? WHERE id=? AND recipient_user_id=? AND read_at IS NULL",
            Instant.now(), id.toString(), userId.toString());
        if (changed == 0 && jdbc.queryForObject("SELECT count(*) FROM societycrave_notifications WHERE id=? AND recipient_user_id=?",
            Integer.class, id.toString(), userId.toString()) == 0) notFound();
    }

    @Transactional
    public void markAllNotificationsRead(UUID userId) {
        jdbc.update("UPDATE societycrave_notifications SET read_at=? WHERE recipient_user_id=? AND read_at IS NULL",
            Instant.now(), userId.toString());
    }

    @Transactional
    public ReviewView createReview(UUID userId, UUID orderId, int rating, String body) {
        if (rating < 1 || rating > 5) bad("Rating must be between 1 and 5");
        FoodOrder order = participantOrder(userId, orderId);
        if (!order.getResidentUserId().equals(userId) || !FoodOrder.Status.FULFILLED.equals(order.getStatus())
            || order.getChef().getUserId().equals(userId)) conflict("Only a resident with a fulfilled order can review this meal");
        Instant now = Instant.now();
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                INSERT INTO societycrave_reviews(id,order_id,resident_user_id,chef_id,listing_id,rating,body,created_at,updated_at)
                VALUES(?,?,?,?,?,?,?,?,?)
                """, id.toString(), orderId.toString(), userId.toString(), order.getChef().getId().toString(),
                order.getListing().getId().toString(), rating, nullableClean(body, 2000), now, now);
        } catch (DuplicateKeyException duplicate) {
            conflict("This order already has a review");
        }
        return new ReviewView(id, orderId, rating, nullableClean(body, 2000), now, "VISIBLE");
    }

    @Transactional(readOnly = true)
    public ReviewView reviewForOrder(UUID userId, UUID orderId) {
        FoodOrder order = participantOrder(userId, orderId);
        if (!order.getResidentUserId().equals(userId)) notFound();
        List<ReviewView> found = jdbc.query("""
            SELECT id,order_id,rating,body,created_at,moderation_status FROM societycrave_reviews
            WHERE order_id=? AND resident_user_id=?
            """, (rs, row) -> new ReviewView(uuid(rs,"id"),uuid(rs,"order_id"),rs.getInt("rating"),rs.getString("body"),
                rs.getTimestamp("created_at").toInstant(),rs.getString("moderation_status")), orderId.toString(),userId.toString());
        return found.stream().findFirst().orElse(null);
    }

    @Transactional
    public ReviewView editReview(UUID userId, UUID reviewId, int rating, String body) {
        if (rating < 1 || rating > 5) bad("Rating must be between 1 and 5");
        List<ReviewView> existing = jdbc.query("SELECT id,order_id,rating,body,created_at,moderation_status FROM societycrave_reviews WHERE id=?",
            (rs, row) -> new ReviewView(uuid(rs,"id"), uuid(rs,"order_id"), rs.getInt("rating"),rs.getString("body"),
                rs.getTimestamp("created_at").toInstant(),rs.getString("moderation_status")), reviewId.toString());
        UUID owner = jdbc.query("SELECT resident_user_id FROM societycrave_reviews WHERE id=?",
            rs -> rs.next() ? UUID.fromString(rs.getString(1)) : null, reviewId.toString());
        if (existing.isEmpty() || !userId.equals(owner)) notFound();
        participantOrder(userId,existing.get(0).orderId());
        Instant now=Instant.now();
        jdbc.update("UPDATE societycrave_reviews SET rating=?,body=?,updated_at=? WHERE id=? AND resident_user_id=?",
            rating, nullableClean(body,2000),now,reviewId.toString(),userId.toString());
        ReviewView old=existing.get(0);
        return new ReviewView(reviewId,old.orderId(),rating,nullableClean(body,2000),old.createdAt(),old.status());
    }

    @Transactional(readOnly = true)
    public RatingSummary ratingForChef(UUID userId,UUID chefId) {
        Chef chef=chefRepository.findById(chefId).orElseThrow(()->notFoundException());
        identity.requireActiveMembership(userId,chef.getSocietyId());
        Object[] row=jdbc.queryForObject("SELECT COALESCE(AVG(rating),0),COUNT(*) FROM societycrave_reviews WHERE chef_id=? AND moderation_status='VISIBLE'",
            (rs,n)->new Object[]{rs.getDouble(1),rs.getLong(2)},chefId.toString());
        return new RatingSummary((Double)row[0],(Long)row[1]);
    }

    @Transactional(readOnly = true)
    public PageResult<ReviewView> reviewsForListing(UUID userId, UUID listingId, int page, int size) {
        Listing listing=listings.findById(listingId).orElseThrow(()->notFoundException());
        identity.requireActiveMembership(userId, listing.getSocietyId());
        PageRequest request=page(page,size);
        Long total=jdbc.queryForObject("SELECT count(*) FROM societycrave_reviews WHERE listing_id=? AND moderation_status='VISIBLE'",Long.class,listingId.toString());
        List<ReviewView> result=jdbc.query("SELECT id,order_id,rating,body,created_at,moderation_status FROM societycrave_reviews WHERE listing_id=? AND moderation_status='VISIBLE' ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
            (rs,n)->new ReviewView(uuid(rs,"id"),uuid(rs,"order_id"),rs.getInt("rating"),rs.getString("body"),rs.getTimestamp("created_at").toInstant(),rs.getString("moderation_status")), listingId.toString(),request.size(),request.offset());
        return new PageResult<>(result,page,size,total==null?0:total);
    }

    @Transactional
    public void moderateReview(UUID reviewId, boolean visible) {
        if (jdbc.update("UPDATE societycrave_reviews SET moderation_status=?,updated_at=? WHERE id=?",
            visible?"VISIBLE":"HIDDEN",Instant.now(),reviewId.toString())==0) notFound();
    }

    @Transactional(readOnly=true)
    public PageResult<AdminReviewView> reviewsForAdmin(String status,int page,int size){
        PageRequest request=page(page,size);
        String filter = status == null || status.isBlank() ? null : status.trim().toUpperCase(java.util.Locale.ROOT);
        if (filter != null && !List.of("VISIBLE", "HIDDEN").contains(filter)) bad("Review status filter is invalid");
        Long total = filter == null
            ? jdbc.queryForObject("SELECT count(*) FROM societycrave_reviews", Long.class)
            : jdbc.queryForObject("SELECT count(*) FROM societycrave_reviews WHERE moderation_status=?", Long.class, filter);
        String sql = """
            SELECT r.id,r.order_id,r.rating,r.body,r.moderation_status,r.created_at,l.title,c.display_name
            FROM societycrave_reviews r JOIN societycrave_listings l ON l.id=r.listing_id
            JOIN societycrave_chefs c ON c.id=r.chef_id
            """ + (filter == null ? "" : " WHERE r.moderation_status=?") + " ORDER BY r.created_at DESC,r.id DESC LIMIT ? OFFSET ?";
        org.springframework.jdbc.core.RowMapper<AdminReviewView> mapper=(rs,n)->new AdminReviewView(
            uuid(rs,"id"),uuid(rs,"order_id"),rs.getInt("rating"),rs.getString("body"),
            rs.getString("moderation_status"),rs.getTimestamp("created_at").toInstant(),
            rs.getString("title"),rs.getString("display_name"));
        List<AdminReviewView> values = filter == null
            ? jdbc.query(sql,mapper,request.size(),request.offset())
            : jdbc.query(sql,mapper,filter,request.size(),request.offset());
        return new PageResult<>(values,page,size,total==null?0:total);
    }

    @Transactional(readOnly=true)
    public PageResult<PickupOperationalView> pickupOperations(int page,int size){
        PageRequest request=page(page,size);
        Long total=jdbc.queryForObject("SELECT count(*) FROM societycrave_pickup_verifications",Long.class);
        List<PickupOperationalView> values=jdbc.query("""
            SELECT p.order_id,o.status,p.attempts,p.generation,p.expires_at,p.verified_at,p.updated_at
            FROM societycrave_pickup_verifications p JOIN societycrave_orders o ON o.id=p.order_id
            ORDER BY p.updated_at DESC,p.order_id DESC LIMIT ? OFFSET ?
            """,(rs,n)->new PickupOperationalView(uuid(rs,"order_id"),rs.getString("status"),rs.getInt("attempts"),
                rs.getInt("generation"),rs.getTimestamp("expires_at").toInstant(),
                rs.getTimestamp("verified_at")==null?null:rs.getTimestamp("verified_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant()),request.size(),request.offset());
        return new PageResult<>(values,page,size,total==null?0:total);
    }

    @Transactional
    public void favouriteListing(UUID userId, UUID listingId, boolean add) {
        Listing listing=listings.findById(listingId).orElseThrow(()->notFoundException());
        identity.requireActiveMembership(userId,listing.getSocietyId());
        if (add && listing.getChef().getUserId().equals(userId)) conflict("You cannot favourite your own listing");
        if (add && listing.getStatus()!=Listing.Status.ACTIVE) conflict("Unavailable listings cannot be favourited");
        if(add) jdbc.update("INSERT IGNORE INTO societycrave_favourites(id,user_id,listing_id,created_at) VALUES(?,?,?,?)",
            UUID.randomUUID().toString(),userId.toString(),listingId.toString(),Instant.now());
        else jdbc.update("DELETE FROM societycrave_favourites WHERE user_id=? AND listing_id=?",userId.toString(),listingId.toString());
    }

    @Transactional
    public void favouriteChef(UUID userId, UUID chefId, boolean add) {
        Chef chef=chefRepository.findById(chefId).orElseThrow(()->notFoundException());
        identity.requireActiveMembership(userId,chef.getSocietyId());
        if (add && chef.getUserId().equals(userId)) conflict("You cannot favourite your own chef profile");
        if(add) jdbc.update("INSERT IGNORE INTO societycrave_favourites(id,user_id,chef_id,created_at) VALUES(?,?,?,?)",
            UUID.randomUUID().toString(),userId.toString(),chefId.toString(),Instant.now());
        else jdbc.update("DELETE FROM societycrave_favourites WHERE user_id=? AND chef_id=?",userId.toString(),chefId.toString());
    }

    @Transactional(readOnly = true)
    public List<FavouriteView> favourites(UUID userId) {
        List<ScopedFavourite> rows=jdbc.query("""
            SELECT f.listing_id,f.chef_id,l.title,c.display_name AS chef_name,l.status AS listing_status,
                   COALESCE(l.society_id,c.society_id) AS society_id
            FROM societycrave_favourites f
            LEFT JOIN societycrave_listings l ON l.id=f.listing_id
            LEFT JOIN societycrave_chefs c ON c.id=COALESCE(f.chef_id,l.chef_id)
            WHERE f.user_id=? ORDER BY f.created_at DESC
            """,(rs,n)->new ScopedFavourite(new FavouriteView(rs.getString("listing_id")==null?null:UUID.fromString(rs.getString("listing_id")),
                rs.getString("chef_id")==null?null:UUID.fromString(rs.getString("chef_id")),rs.getString("title"),
                rs.getString("chef_name"),rs.getString("listing_status")),UUID.fromString(rs.getString("society_id"))),userId.toString());
        return rows.stream().filter(row->{try{identity.requireActiveMembership(userId,row.societyId());return true;}
            catch(ResponseStatusException forbidden){return false;}}).map(ScopedFavourite::favourite).toList();
    }

    /** Returns the one-time pickup code only to the resident. The database stores only a keyed HMAC. */
    @Transactional
    public PickupCode issuePickupCode(UUID residentId, UUID orderId) {
        participantOrder(residentId,orderId);
        FoodOrder order=orders.findByIdForUpdate(orderId).orElseThrow(()->notFoundException());
        if(!order.getResidentUserId().equals(residentId)) notFound();
        requirePickupEligible(order);
        List<Instant> active=jdbc.query("SELECT expires_at,verified_at FROM societycrave_pickup_verifications WHERE order_id=? FOR UPDATE",
            (rs,n)->rs.getTimestamp("verified_at")==null?rs.getTimestamp("expires_at").toInstant():Instant.MAX,orderId.toString());
        Instant now=Instant.now();
        if(!active.isEmpty() && (active.get(0).equals(Instant.MAX))) conflict("Pickup has already been verified");
        if(!active.isEmpty() && active.get(0).isAfter(now)) conflict("A pickup code is already active; wait for it to expire before requesting another");
        String code=String.format(java.util.Locale.ROOT,"%06d",random.nextInt(1_000_000));
        jdbc.update("""
            INSERT INTO societycrave_pickup_verifications(order_id,code_hmac,expires_at,attempts,generation,updated_at)
            VALUES(?,?,?,0,1,?) ON DUPLICATE KEY UPDATE code_hmac=VALUES(code_hmac),expires_at=VALUES(expires_at),
            attempts=0,generation=generation+1,updated_at=VALUES(updated_at)
            """,orderId.toString(),hmac(orderId,code),now.plus(10,ChronoUnit.MINUTES),now);
        return new PickupCode(code,now.plus(10,ChronoUnit.MINUTES));
    }

    @Transactional(noRollbackFor=InvalidPickupCodeException.class)
    public FoodOrder verifyPickupCode(UUID chefUserId, UUID orderId, String supplied) {
        Chef chef=chefs.requireOwnedActiveChef(chefUserId);
        FoodOrder order=orders.findByIdForUpdate(orderId).orElseThrow(()->notFoundException());
        if(!order.getChef().getId().equals(chef.getId())) notFound();
        requirePickupEligible(order);
        List<PickupRow> rows=jdbc.query("SELECT code_hmac,expires_at,attempts,verified_at FROM societycrave_pickup_verifications WHERE order_id=? FOR UPDATE",
            (rs,n)->new PickupRow(rs.getString("code_hmac"),rs.getTimestamp("expires_at").toInstant(),rs.getInt("attempts"),rs.getTimestamp("verified_at")!=null),orderId.toString());
        if(rows.isEmpty()) conflict("Resident has not generated a pickup code");
        PickupRow record=rows.get(0);
        if(record.verified()) conflict("Pickup code has already been used");
        if(record.attempts()>=MAX_OTP_ATTEMPTS) conflict("Pickup code verification is locked; ask the resident to request a new code");
        if(record.expiresAt().isBefore(Instant.now())) conflict("Pickup code has expired");
        boolean valid=supplied!=null && supplied.matches("[0-9]{6}")
            && MessageDigest.isEqual(record.codeHmac().getBytes(StandardCharsets.US_ASCII),hmac(orderId,supplied).getBytes(StandardCharsets.US_ASCII));
        if(!valid){jdbc.update("UPDATE societycrave_pickup_verifications SET attempts=attempts+1,updated_at=? WHERE order_id=?",Instant.now(),orderId.toString());throw new InvalidPickupCodeException();}
        if(order.getPaymentMethod()==FoodOrder.PaymentMethod.CASH_ON_PICKUP && order.getPaymentStatus()!=FoodOrder.PaymentStatus.COLLECTED)
            conflict("Chef must confirm cash collection before completing pickup");
        if(order.getPaymentMethod()==FoodOrder.PaymentMethod.RAZORPAY && order.getPaymentStatus()!=FoodOrder.PaymentStatus.PAID)
            conflict("Online payment must be confirmed before pickup");
        if(order.getStatus()!=FoodOrder.Status.READY_FOR_PICKUP) conflict("Order is not ready for pickup");
        Listing listing=listings.findByIdForUpdate(order.getListing().getId()).orElseThrow(()->notFoundException());
        listing.complete(order.getQuantity());
        order.transitionTo(FoodOrder.Status.FULFILLED);
        jdbc.update("UPDATE societycrave_pickup_verifications SET verified_at=?,updated_at=? WHERE order_id=? AND verified_at IS NULL",
            Instant.now(),Instant.now(),orderId.toString());
        notifications.create(order.getResidentUserId(),"order:fulfilled:"+orderId,"ORDER_FULFILLED","Order completed",
            "Your pickup is complete.","ORDER",orderId);
        return order;
    }

    private FoodOrder participantOrder(UUID userId, UUID orderId) {
        FoodOrder order=orders.findDetailedById(orderId).orElseThrow(()->notFoundException());
        if(order.getResidentUserId().equals(userId)) {
            identity.requireActiveMembership(userId,order.getSocietyId());
            return order;
        }
        Chef chef=chefs.requireOwnedActiveChef(userId);
        if(!order.getChef().getId().equals(chef.getId())) notFound();
        return order;
    }

    private static void requirePickupEligible(FoodOrder order) {
        if(order.getStatus()!=FoodOrder.Status.READY_FOR_PICKUP) conflict("Order is not ready for pickup");
        if(order.getPaymentMethod()==FoodOrder.PaymentMethod.RAZORPAY && order.getPaymentStatus()!=FoodOrder.PaymentStatus.PAID)
            conflict("Online payment must be confirmed before pickup");
        if(order.getPaymentMethod()==FoodOrder.PaymentMethod.CASH_ON_PICKUP && order.getPaymentStatus()!=FoodOrder.PaymentStatus.COLLECTED)
            conflict("Cash must be collected before pickup verification");
    }

    private String hmac(UUID orderId,String code) {
        try { Mac mac=Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(otpKey,"HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(("societycrave:pickup:"+orderId+":"+code).getBytes(StandardCharsets.UTF_8)));
        } catch(Exception exception){throw new IllegalStateException("Pickup verification could not be initialized");}
    }
    private static PageRequest page(int page,int size){if(page<0||size<1||size>MAX_PAGE_SIZE) bad("Page must be non-negative and size must be 1 to 50");return new PageRequest(page,size);}
    private static String clean(String value,int max,String label){if(value==null||value.isBlank()||value.trim().length()>max||value.codePoints().anyMatch(Character::isISOControl)) bad(label+" is required and must be at most "+max+" characters");return value.trim();}
    private static String nullableClean(String value,int max){if(value==null||value.isBlank())return null;if(value.trim().length()>max||value.codePoints().anyMatch(Character::isISOControl)) bad("Review text is too long or invalid");return value.trim();}
    private static UUID uuid(ResultSet rs,String name)throws SQLException{return UUID.fromString(rs.getString(name));}
    private static NotificationView notification(ResultSet rs)throws SQLException{return new NotificationView(uuid(rs,"id"),rs.getString("event_type"),rs.getString("title"),rs.getString("message"),rs.getString("resource_type"),uuid(rs,"resource_id"),rs.getTimestamp("created_at").toInstant(),rs.getTimestamp("read_at")==null?null:rs.getTimestamp("read_at").toInstant());}
    private static ResponseStatusException notFoundException(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Resource not found");}
    private static void notFound(){throw notFoundException();}
    private static void bad(String message){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
    private static void conflict(String message){throw new ResponseStatusException(HttpStatus.CONFLICT,message);}

    private static final class InvalidPickupCodeException extends ResponseStatusException {
        private InvalidPickupCodeException(){super(HttpStatus.BAD_REQUEST,"Pickup code is invalid");}
    }

    private record PageRequest(int page,int size){int offset(){return page*size;}}
    private record PickupRow(String codeHmac,Instant expiresAt,int attempts,boolean verified){}
    private record ScopedFavourite(FavouriteView favourite,UUID societyId){}
    public record PageResult<T>(List<T> items,int page,int size,long totalElements){}
    public record MessageView(UUID id,UUID orderId,UUID senderUserId,String body,Instant createdAt,Instant readAt){}
    public record ConversationView(UUID orderId,String title,String status,String chefName,UUID otherParticipantUserId,int unreadCount,Instant lastMessageAt){}
    public record NotificationView(UUID id,String type,String title,String message,String resourceType,UUID resourceId,Instant createdAt,Instant readAt){}
    public record ReviewView(UUID id,UUID orderId,int rating,String body,Instant createdAt,String status){}
    public record RatingSummary(double average,long count){}
    public record AdminReviewView(UUID id,UUID orderId,int rating,String body,String status,Instant createdAt,String listingTitle,String chefName){}
    public record PickupOperationalView(UUID orderId,String orderStatus,int attempts,int generation,Instant expiresAt,Instant verifiedAt,Instant updatedAt){}
    public record FavouriteView(UUID listingId,UUID chefId,String listingTitle,String chefName,String listingStatus){}
    public record PickupCode(String code,Instant expiresAt){}
}
