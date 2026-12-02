package com.oursociety.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Runtime limits for optional AI features; ordinary Marketplace flows do not depend on these settings. */
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {
    private boolean enabled;
    private Duration requestTimeout = Duration.ofSeconds(12);
    private Duration cooldown = Duration.ofSeconds(30);
    private int perUserPerMinute = 4;
    private int globalPerMinute = 20;
    private boolean recommendationsEnabled = true;
    private boolean searchEnabled = true;
    private boolean descriptionsEnabled = true;
    private boolean chefAdviceEnabled = true;
    private boolean chatEnabled = true;
    private boolean complaintSummariesEnabled = true;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public Duration getRequestTimeout() { return requestTimeout; }
    public void setRequestTimeout(Duration requestTimeout) { this.requestTimeout = requestTimeout; }
    public Duration getCooldown() { return cooldown; }
    public void setCooldown(Duration cooldown) { this.cooldown = cooldown; }
    public int getPerUserPerMinute() { return perUserPerMinute; }
    public void setPerUserPerMinute(int perUserPerMinute) { this.perUserPerMinute = perUserPerMinute; }
    public int getGlobalPerMinute() { return globalPerMinute; }
    public void setGlobalPerMinute(int globalPerMinute) { this.globalPerMinute = globalPerMinute; }
    public boolean isRecommendationsEnabled() { return recommendationsEnabled; }
    public void setRecommendationsEnabled(boolean enabled) { recommendationsEnabled = enabled; }
    public boolean isSearchEnabled() { return searchEnabled; }
    public void setSearchEnabled(boolean enabled) { searchEnabled = enabled; }
    public boolean isDescriptionsEnabled() { return descriptionsEnabled; }
    public void setDescriptionsEnabled(boolean enabled) { descriptionsEnabled = enabled; }
    public boolean isChefAdviceEnabled() { return chefAdviceEnabled; }
    public void setChefAdviceEnabled(boolean enabled) { chefAdviceEnabled = enabled; }
    public boolean isChatEnabled() { return chatEnabled; }
    public void setChatEnabled(boolean enabled) { chatEnabled = enabled; }
    public boolean isComplaintSummariesEnabled() { return complaintSummariesEnabled; }
    public void setComplaintSummariesEnabled(boolean enabled) { complaintSummariesEnabled = enabled; }
}
