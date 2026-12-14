package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * PorGram settings: ghost mode and message saving.
 * Every ghost-mode switch works only while the master switch is on.
 */
public class PorGramConfig {

    private static final String PREFS_NAME = "porgram";

    public static final String KEY_GHOST_ENABLED = "ghost_enabled";
    public static final String KEY_GHOST_NO_READ = "ghost_no_read";
    public static final String KEY_GHOST_NO_STORIES = "ghost_no_stories";
    public static final String KEY_GHOST_NO_ONLINE = "ghost_no_online";
    public static final String KEY_GHOST_NO_TYPING = "ghost_no_typing";
    public static final String KEY_SAVE_DELETED = "save_deleted";
    public static final String KEY_SAVE_EDITS = "save_edits";
    public static final String KEY_SECRET_SCREENSHOTS = "secret_screenshots";
    public static final String KEY_BYPASS_NOFORWARDS = "bypass_noforwards";
    public static final String KEY_FORCE_GLASS = "force_glass";

    // cached: read for every deserialized message
    private static volatile int secretScreenshotsCache = -1;
    private static volatile int bypassNoForwardsCache = -1;
    private static volatile int forceGlassCache = -1;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean get(String key, boolean def) {
        return prefs().getBoolean(key, def);
    }

    public static void set(String key, boolean value) {
        prefs().edit().putBoolean(key, value).apply();
        if (KEY_SECRET_SCREENSHOTS.equals(key)) {
            secretScreenshotsCache = value ? 1 : 0;
        } else if (KEY_BYPASS_NOFORWARDS.equals(key)) {
            bypassNoForwardsCache = value ? 1 : 0;
        } else if (KEY_FORCE_GLASS.equals(key)) {
            forceGlassCache = value ? 1 : 0;
        }
    }

    // raw values of the switches (what is shown in settings)
    public static boolean isGhostEnabled() {
        return get(KEY_GHOST_ENABLED, false);
    }

    public static boolean isOptionOn(String key) {
        boolean def = !KEY_SAVE_DELETED.equals(key) && !KEY_SAVE_EDITS.equals(key);
        if (KEY_FORCE_GLASS.equals(key)) {
            def = true;
        }
        return get(key, def);
    }

    // effective values (what the rest of the app asks)
    public static boolean noRead() {
        return isGhostEnabled() && isOptionOn(KEY_GHOST_NO_READ);
    }

    public static boolean noStories() {
        return isGhostEnabled() && isOptionOn(KEY_GHOST_NO_STORIES);
    }

    public static boolean noOnline() {
        return isGhostEnabled() && isOptionOn(KEY_GHOST_NO_ONLINE);
    }

    public static boolean noTyping() {
        return isGhostEnabled() && isOptionOn(KEY_GHOST_NO_TYPING);
    }

    public static boolean saveDeleted() {
        return get(KEY_SAVE_DELETED, false);
    }

    public static boolean saveEdits() {
        return get(KEY_SAVE_EDITS, false);
    }

    /** Screenshots and screen recording in secret chats. */
    public static boolean allowSecretScreenshots() {
        int v = secretScreenshotsCache;
        if (v < 0) {
            v = get(KEY_SECRET_SCREENSHOTS, true) ? 1 : 0;
            secretScreenshotsCache = v;
        }
        return v == 1;
    }+
    /** Ignore "restrict saving content" (forwarding, copying, saving, screenshots) in chats. */
    public static boolean bypassNoForwards() {
        int v = bypassNoForwardsCache;
        if (v < 0) {
            if (ApplicationLoader.applicationContext == null) {
                return false;
            }
            v = get(KEY_BYPASS_NOFORWARDS, true) ? 1 : 0;
            bypassNoForwardsCache = v;
        }
        return v == 1;
    }

    /** Glass / blur effects are turned on even where the device performance class would switch them off. */
    public static boolean forceGlass() {
        int v = forceGlassCache;
        if (v < 0) {
            if (ApplicationLoader.applicationContext == null) {
                return false;
            }
            v = get(KEY_FORCE_GLASS, true) ? 1 : 0;
            forceGlassCache = v;
        }
        return v == 1;
    }

    // ----- appearance -----
    public static final String KEY_SOFT_ANIM = "soft_anim";
    public static final String KEY_SPRING = "spring_buttons";
    public static final String KEY_MENU_BLUR = "menu_blur";
    public static final String KEY_MENU_LIFT = "menu_lift";
    public static final String KEY_IOS_MENU = "ios_menu";
    public static final String KEY_PROFILE_ID = "profile_id";
    public static final String KEY_CHAT_CARDS = "chat_cards";
    public static final String KEY_CARD_RADIUS = "card_radius";
    public static final String KEY_CARD_GAP = "card_gap";
    public static final String KEY_CARD_SIDE = "card_side";
    public static final String KEY_MENU_BLUR_LEVEL = "menu_blur_level";

    public static final String[] LEVEL_NAMES_RADIUS = {"Малый", "Средний", "Большой", "Круглый"};
    public static final int[] RADIUS_DP = {10, 14, 18, 24};
    public static final String[] LEVEL_NAMES_GAP = {"Нет", "Малый", "Средний", "Большой"};
    public static final int[] GAP_DP = {0, 2, 4, 8};
    public static final String[] LEVEL_NAMES_SIDE = {"Узкие", "Средние", "Широкие"};
    public static final int[] SIDE_DP = {6, 10, 14};

    public static final String[] LEVEL_NAMES_BLUR = {"Слабое", "Среднее", "Сильное", "Максимум"};
    public static final int[] BLUR_AMOUNT = {10, 15, 22, 32};

    public static int menuBlurLevel() {
        return Math.max(0, Math.min(BLUR_AMOUNT.length - 1, getInt(KEY_MENU_BLUR_LEVEL, 2)));
    }

    /** Value for AndroidUtilities.makeGlobalBlurBitmap: the bigger, the blurrier. */
    public static int menuBlurAmount() {
        if (ApplicationLoader.applicationContext == null) {
            return 15;
        }
        return BLUR_AMOUNT[menuBlurLevel()];
    }

    public static int getInt(String key, int def) {
        return prefs().getInt(key, def);
    }

    public static void setInt(String key, int value) {
        prefs().edit().putInt(key, value).apply();
    }

    public static boolean softAnimations() {
        return get(KEY_SOFT_ANIM, true);
    }

    public static boolean springButtons() {
        return get(KEY_SPRING, true);
    }

    public static boolean menuBlur() {
        return get(KEY_MENU_BLUR, true);
    }

    /** The selected message sits between the reactions and the menu, not under the menu. */
    public static boolean iosMenu() {
        return get(KEY_IOS_MENU, true);
    }

    public static boolean profileId() {
        return get(KEY_PROFILE_ID, true);
    }

    public static boolean menuLift() {
        return get(KEY_MENU_LIFT, true);
    }

    private static volatile int chatCardsCache = -1;

    public static boolean chatCards() {
        int v = chatCardsCache;
        if (v < 0) {
            if (ApplicationLoader.applicationContext == null) {
                return false;
            }
            v = get(KEY_CHAT_CARDS, true) ? 1 : 0;
            chatCardsCache = v;
        }
        return v == 1;
    }

    public static void setChatCards(boolean value) {
        chatCardsCache = value ? 1 : 0;
        set(KEY_CHAT_CARDS, value);
    }

    public static int cardRadiusLevel() {
        return Math.max(0, Math.min(RADIUS_DP.length - 1, getInt(KEY_CARD_RADIUS, 2)));
    }

    public static int cardGapLevel() {
        return Math.max(0, Math.min(GAP_DP.length - 1, getInt(KEY_CARD_GAP, 1)));
    }

    public static int cardSideLevel() {
        return Math.max(0, Math.min(SIDE_DP.length - 1, getInt(KEY_CARD_SIDE, 1)));
    }

    // ----- media -----
    public static final String KEY_MUTED_AS_VIDEO = "muted_as_video";

    /** A video sent without sound stays a regular video, not a GIF. */
    public static boolean mutedAsVideo() {
        return get(KEY_MUTED_AS_VIDEO, true);
    }

    // ----- auto reply ("away") -----
    public static final String KEY_AR_ENABLED = "ar_enabled";
    public static final String KEY_AR_TEXT = "ar_text";
    public static final String KEY_AR_PINNED = "ar_pinned";
    public static final String KEY_AR_DELAY = "ar_delay_min";
    public static final String KEY_AR_COOLDOWN = "ar_cooldown_min";
    public static final String KEY_AR_SCHEDULE = "ar_schedule";
    public static final String KEY_AR_FROM = "ar_from";
    public static final String KEY_AR_TO = "ar_to";
    public static final String KEY_AR_CONTACTS = "ar_contacts_only";
    public static final String KEY_AR_MUTED = "ar_skip_muted";
    public static final String KEY_AR_EXCLUDED = "ar_excluded";

    public static final int[] AR_DELAY_OPTIONS = {0, 1, 3, 5, 10, 15, 30};
    public static final int[] AR_COOLDOWN_OPTIONS = {1, 5, 10, 15, 30, 60, 180};

    public static String getString(String key, String def) {
        return prefs().getString(key, def);
    }

    public static void setString(String key, String value) {
        prefs().edit().putString(key, value).apply();
    }

    public static boolean autoReplyEnabled() {
        return get(KEY_AR_ENABLED, false);
    }

    public static String autoReplyText() {
        return getString(KEY_AR_TEXT, "Сейчас меня нет на месте. Отвечу, как только смогу.");
    }

    public static boolean autoReplyUsePinned() {
        return get(KEY_AR_PINNED, true);
    }

    /** Minutes without activity before the auto reply starts working. */
    public static int autoReplyDelayMin() {
        return getInt(KEY_AR_DELAY, 3);
    }

    /** Minutes during which one chat is not answered again. */
    public static int autoReplyCooldownMin() {
        return getInt(KEY_AR_COOLDOWN, 5);
    }

    public static boolean autoReplyScheduled() {
        return get(KEY_AR_SCHEDULE, false);
    }

    /** Minutes since midnight. */
    public static int autoReplyFrom() {
        return getInt(KEY_AR_FROM, 22 * 60);
    }

    public static int autoReplyTo() {
        return getInt(KEY_AR_TO, 8 * 60);
    }

    public static boolean autoReplyContactsOnly() {
        return get(KEY_AR_CONTACTS, false);
    }

    public static boolean autoReplySkipMuted() {
        return get(KEY_AR_MUTED, true);
    }

    public static java.util.HashSet<Long> autoReplyExcluded() {
        java.util.HashSet<Long> set = new java.util.HashSet<>();
        String raw = getString(KEY_AR_EXCLUDED, "");
        if (raw != null && !raw.isEmpty()) {
            for (String part : raw.split(",")) {
                try {
                    set.add(Long.parseLong(part.trim()));
                } catch (Exception ignore) {
                }
            }
        }
        return set;
    }

    public static void setAutoReplyExcluded(java.util.Collection<Long> ids) {
        StringBuilder sb = new StringBuilder();
        for (Long id : ids) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(id);
        }
        setString(KEY_AR_EXCLUDED, sb.toString());
    }

    // ----- calls -----
    public static final String KEY_CALL_REC = "call_record_mode";
    public static final String KEY_CALL_FLASH = "call_flash";
    public static final String KEY_GLASS_CALLS = "glass_calls";
    public static final String[] CALL_REC_NAMES = {"Выкл", "Всегда", "Если включалась камера"};

    /** 0 off, 1 always, 2 only when a camera was on at least once. */
    public static int callRecordMode() {
        return Math.max(0, Math.min(2, getInt(KEY_CALL_REC, 0)));
    }

    public static boolean callFlash() {
        return get(KEY_CALL_FLASH, true);
    }

    public static boolean glassCalls() {
        return get(KEY_GLASS_CALLS, true);
    }

    // ----- pinned chats, animation speed -----
    public static final String KEY_UNLIMITED_PINS = "unlimited_pins";
    public static final String KEY_ANIM_LEVEL = "anim_level";
    public static final String[] ANIM_NAMES = {"Обычная", "Плавная", "Очень плавная"};
    public static final float[] ANIM_SCALE = {1f, 1.35f, 1.7f};

    public static boolean unlimitedPins() {
        return get(KEY_UNLIMITED_PINS, true);
    }

    public static int animLevel() {
        return Math.max(0, Math.min(ANIM_SCALE.length - 1, getInt(KEY_ANIM_LEVEL, 1)));
    }

    private static volatile float animScaleCache = -1f;

    /** Multiplier for the duration of the main menu and screen animations. */
    public static float animScale() {
        float v = animScaleCache;
        if (v < 0) {
            if (ApplicationLoader.applicationContext == null) {
                return 1.35f;
            }
            v = ANIM_SCALE[animLevel()];
            animScaleCache = v;
        }
        return v;
    }

    public static void setAnimLevel(int level) {
        setInt(KEY_ANIM_LEVEL, level);
        animScaleCache = ANIM_SCALE[Math.max(0, Math.min(ANIM_SCALE.length - 1, level))];
    }
}
