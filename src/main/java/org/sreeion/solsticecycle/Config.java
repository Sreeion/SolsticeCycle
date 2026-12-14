package org.sreeion.solsticecycle;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.sreeion.solsticecycle.season.SeasonalSky;

// Config for the seasonal day/night cycle.
@EventBusSubscriber(modid = Main.MODID, bus = EventBusSubscriber.Bus.MOD)
public class Config {
    /**
     * Latitude presets. {@link #CUSTOM} falls back to the numeric "latitude" option.
     */
    public enum LatitudePreset {
        CUSTOM("custom", "Custom", null),
        DEFAULT("default", "Default", 45.00),
        MOSCOW("moscow", "Moscow", 55.75),
        SAINT_PETERSBURG("saint_petersburg", "Saint Petersburg", 59.93),
        LONDON("london", "London", 51.5),
        REYKJAVIK("reykjavik", "Reykjavik", 64.15),
        TROMSO("tromso", "Tromso (polar day/night demo)", 69.65),
        EQUATOR("equator", "Equator", 0.0);

        private final String id;
        private final String displayName;
        private final Double degrees;

        LatitudePreset(String id, String displayName, Double degrees) {
            this.id = id;
            this.displayName = displayName;
            this.degrees = degrees;
        }

        public String id() {
            return id;
        }

        public String displayName() {
            return displayName;
        }

        public Double degrees() {
            return degrees;
        }

        public static LatitudePreset byId(String id) {
            for (LatitudePreset preset : values()) {
                if (preset.id.equalsIgnoreCase(id)) {
                    return preset;
                }
            }
            return CUSTOM;
        }
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    private static final ModConfigSpec.BooleanValue SEASONAL_DAYLIGHT = BUILDER
            .comment("Whether the length of day and night changes with the seasons (requires Serene Seasons).")
            .define("seasonalDaylight", true);

    private static final ModConfigSpec.BooleanValue SEASONAL_SUN_ANGLE = BUILDER
            .comment("Whether the sun's daily arc tilts with the seasons, like at different latitudes.")
            .define("seasonalSunAngle", true);

    private static final ModConfigSpec.ConfigValue<String> LATITUDE_PRESET = BUILDER
            .comment("Latitude preset: custom, moscow, saint_petersburg, london, reykjavik, tromso, equator.")
            .define("latitudePreset", "default", Config::isValidPreset);

    private static final ModConfigSpec.DoubleValue LATITUDE = BUILDER
            .comment("Custom world latitude in degrees (-90..90), used when latitudePreset is \"custom\".")
            .defineInRange("latitude", 45.0, -90.0, 90.0);

    static final ModConfigSpec SPEC = BUILDER.build();

    public static boolean seasonalDaylight;
    public static boolean seasonalSunAngle;
    /** Effective latitude in degrees, resolved from the preset or the custom value. */
    public static double latitude;

    // Last resolved preset/custom values, kept in sync by reload() and
    // applySyncedValues(). Used for the unload snapshot where the spec may
    // already be gone and the synced fields are stale.
    private static String resolvedPresetId = "default";
    private static double resolvedCustomLatitude = 45.0;

    // The loaded SERVER ModConfig, captured from ModConfigEvent. Needed to
    // persist spec changes: NeoForge never writes mod configs back to disk on
    // unload, so values changed via the screen/commands must be saved manually.
    private static ModConfig serverConfig;

    // Values received from the server via ConfigSyncPayload, or chosen in the
    // config screen before a world (and therefore the SERVER spec) is loaded.
    // They take precedence whenever the spec is not loaded.
    private static boolean clientSynced;
    private static boolean pendingUnsaved;
    private static boolean syncedDaylight = true;
    private static boolean syncedSunAngle = true;
    private static String syncedPresetId = "default";
    private static double syncedCustomLatitude = 45.0;

    private static boolean isValidPreset(Object obj) {
        if (!(obj instanceof String id)) {
            return false;
        }
        for (LatitudePreset preset : LatitudePreset.values()) {
            if (preset.id.equalsIgnoreCase(id)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        if (!event.getConfig().getModId().equals(Main.MODID)) {
            return;
        }
        if (event.getConfig().getType() == ModConfig.Type.SERVER) {
            serverConfig = event.getConfig();
        }
        // On world exit the spec unloads and the synced/pending fields become
        // the source of truth again (main-menu screen). Snapshot the world's
        // effective values into them so the menu keeps showing the real
        // settings instead of stale pre-world choices.
        if (event instanceof ModConfigEvent.Unloading) {
            syncedDaylight = seasonalDaylight;
            syncedSunAngle = seasonalSunAngle;
            syncedPresetId = resolvedPresetId;
            syncedCustomLatitude = resolvedCustomLatitude;
            return;
        }
        // Settings chosen on the main menu (spec was not loaded yet) are written
        // into the freshly loaded spec so they persist for this world.
        if (pendingUnsaved && !clientSynced) {
            SEASONAL_DAYLIGHT.set(syncedDaylight);
            SEASONAL_SUN_ANGLE.set(syncedSunAngle);
            LATITUDE_PRESET.set(syncedPresetId);
            LATITUDE.set(syncedCustomLatitude);
            pendingUnsaved = false;
        }
        reload();
        if (event instanceof ModConfigEvent.Loading) {
            saveServerConfig();
        }
    }

    /** True when values must live in the synced/pending fields (spec absent). */
    private static boolean useSyncedValues() {
        return clientSynced || !SPEC.isLoaded();
    }

    /** Re-reads all spec values into the runtime fields. */
    public static void reload() {
        SeasonalSky.invalidateParams();
        if (useSyncedValues()) {
            applySyncedValues();
            return;
        }
        seasonalDaylight = SEASONAL_DAYLIGHT.get();
        seasonalSunAngle = SEASONAL_SUN_ANGLE.get();
        resolvedPresetId = LATITUDE_PRESET.get();
        resolvedCustomLatitude = LATITUDE.get();
        LatitudePreset preset = LatitudePreset.byId(resolvedPresetId);
        latitude = preset.degrees() != null ? preset.degrees() : resolvedCustomLatitude;
    }

    /**
     * Writes the current spec values back to solsticecycle-server.toml.
     * NeoForge never persists mod config values on unload — only the file
     * watcher writes files — so explicit saves are required. Skipped whenever
     * the synced/pending values are authoritative (no real file behind them).
     */
    private static void saveServerConfig() {
        if (useSyncedValues()) {
            return;
        }
        try {
            if (serverConfig != null && serverConfig.getLoadedConfig() != null) {
                serverConfig.getLoadedConfig().save();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applySyncedValues() {
        seasonalDaylight = syncedDaylight;
        seasonalSunAngle = syncedSunAngle;
        resolvedPresetId = syncedPresetId;
        resolvedCustomLatitude = syncedCustomLatitude;
        LatitudePreset preset = LatitudePreset.byId(resolvedPresetId);
        latitude = preset.degrees() != null ? preset.degrees() : resolvedCustomLatitude;
    }

    /**
     * Applies config values received from the server. Used on clients where the
     * SERVER-type spec is not loaded; setters update the synced copy instead of
     * writing to the (absent) spec file.
     */
    public static void applyServerSync(boolean daylight, boolean sunAngle, String presetId, double customLatitude) {
        // On an integrated server (singleplayer/LAN host) the SERVER spec is
        // loaded locally, so keep writing to it; only a pure client relies on
        // the synced values.
        clientSynced = !SPEC.isLoaded();
        syncedDaylight = daylight;
        syncedSunAngle = sunAngle;
        syncedPresetId = presetId;
        syncedCustomLatitude = customLatitude;
        // Always apply: the payload is the authoritative server state. On a
        // dedicated client NeoForge's own config sync may already have loaded
        // the spec (so clientSynced == false), in which case ModConfigEvent
        // does not necessarily re-fire — the runtime fields must still be
        // updated from the packet itself.
        SeasonalSky.invalidateParams();
        applySyncedValues();
    }

    public static void setSeasonalDaylight(boolean value) {
        if (useSyncedValues()) {
            syncedDaylight = value;
            pendingUnsaved = true;
        } else {
            SEASONAL_DAYLIGHT.set(value);
        }
        reload();
        saveServerConfig();
    }

    public static void setSeasonalSunAngle(boolean value) {
        if (useSyncedValues()) {
            syncedSunAngle = value;
            pendingUnsaved = true;
        } else {
            SEASONAL_SUN_ANGLE.set(value);
        }
        reload();
        saveServerConfig();
    }

    public static void setLatitudePreset(String presetId) {
        if (useSyncedValues()) {
            syncedPresetId = presetId;
            pendingUnsaved = true;
        } else {
            LATITUDE_PRESET.set(presetId);
        }
        reload();
        saveServerConfig();
    }

    public static void setCustomLatitude(double value) {
        value = Math.max(-90.0, Math.min(90.0, value));
        if (useSyncedValues()) {
            syncedCustomLatitude = value;
            pendingUnsaved = true;
        } else {
            LATITUDE.set(value);
        }
        reload();
        saveServerConfig();
    }

    public static String latitudePresetId() {
        return useSyncedValues() ? syncedPresetId : LATITUDE_PRESET.get();
    }

    public static double customLatitude() {
        return useSyncedValues() ? syncedCustomLatitude : LATITUDE.get();
    }

    /**
     * Re-reads the server config file from disk and applies any values found.
     * Used by the {@code /solsticecycle reload} command so admins can edit the
     * toml and push changes without restarting the server.
     *
     * @return true if the file was found and parsed
     */
    public static boolean reloadFromFile(java.nio.file.Path path) {
        if (!SPEC.isLoaded() || !java.nio.file.Files.isRegularFile(path)) {
            return false;
        }
        try (com.electronwill.nightconfig.core.file.FileConfig file =
                     com.electronwill.nightconfig.core.file.FileConfig.builder(path).sync().build()) {
            file.load();
            Object daylight = file.get("seasonalDaylight");
            Object sunAngle = file.get("seasonalSunAngle");
            Object preset = file.get("latitudePreset");
            Object latitude = file.get("latitude");
            if (daylight instanceof Boolean b) {
                SEASONAL_DAYLIGHT.set(b);
            }
            if (sunAngle instanceof Boolean b) {
                SEASONAL_SUN_ANGLE.set(b);
            }
            if (preset instanceof String id && isValidPreset(id)) {
                LATITUDE_PRESET.set(id);
            }
            if (latitude instanceof Number n) {
                LATITUDE.set(Math.max(-90.0, Math.min(90.0, n.doubleValue())));
            }
            reload();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Snapshot of the current effective values for the sync payload. */
    public static org.sreeion.solsticecycle.network.ConfigSyncPayload syncPayload() {
        return new org.sreeion.solsticecycle.network.ConfigSyncPayload(
                seasonalDaylight, seasonalSunAngle, latitudePresetId(), customLatitude());
    }
}
