package org.sreeion.solsticecycle;

import com.mojang.serialization.Codec;
import dev.isxander.yacl3.config.v3.ConfigEntry;
import dev.isxander.yacl3.config.v3.JsonFileCodecConfig;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import org.sreeion.solsticecycle.season.SeasonalSky;

// Config for the seasonal day/night cycle, persisted through YACL's
// JsonFileCodecConfig (config/solsticecycle.json) and edited through the
// YACL-generated screen (client/SolsticeCycleConfigScreen).
public class Config {
    /**
     * Latitude presets. {@link #CUSTOM} falls back to the numeric "latitude" option.
     */
    public enum LatitudePreset {
        CUSTOM("custom", "Custom", null),
        DEFAULT("default", "Default", 45.00),
        POLARNIGHT("polarnight", "Polar Night", 70.00),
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

    private static final java.nio.file.Path CONFIG_PATH =
            FMLPaths.CONFIGDIR.get().resolve("solsticecycle.json");

    /** Values persisted in config/solsticecycle.json via YACL's codec config. */
    public static final class Store extends JsonFileCodecConfig<Store> {
        public final ConfigEntry<Boolean> seasonalDaylight =
                register("seasonalDaylight", true, Codec.BOOL);
        public final ConfigEntry<String> latitudePreset =
                register("latitudePreset", "default", Codec.STRING);
        public final ConfigEntry<Double> customLatitude =
                register("customLatitude", 45.0, Codec.DOUBLE);

        public Store() {
            super(CONFIG_PATH);
        }
    }

    private static final Store STORE = new Store();

    public static boolean seasonalDaylight;
    /** Effective latitude in degrees, resolved from the preset or the custom value. */
    public static double latitude;

    // Values received from the server via ConfigSyncPayload. On a pure client
    // they override the local file values for the duration of the session;
    // on an integrated server the local file stays authoritative.
    private static boolean clientSynced;
    private static boolean syncedDaylight = true;
    private static String syncedPresetId = "default";
    private static double syncedCustomLatitude = 45.0;

    /** Loads the config file and resolves the effective runtime values. */
    public static void init() {
        STORE.loadFromFile();
        reload();
    }

    /** Re-reads the stored values into the runtime fields. */
    public static void reload() {
        SeasonalSky.invalidateParams();
        seasonalDaylight = daylightSource();
        String presetId = presetSource();
        double customLat = customLatitudeSource();
        LatitudePreset preset = LatitudePreset.byId(presetId);
        latitude = preset.degrees() != null ? preset.degrees() : clampLatitude(customLat);
    }

    private static boolean useSyncedValues() {
        return clientSynced;
    }

    /** True when connected to a dedicated server — config is server-managed and read-only. */
    public static boolean isServerSynced() {
        return clientSynced;
    }

    private static boolean daylightSource() {
        return useSyncedValues() ? syncedDaylight : STORE.seasonalDaylight.get();
    }

    private static String presetSource() {
        return useSyncedValues() ? syncedPresetId : STORE.latitudePreset.get();
    }

    private static double customLatitudeSource() {
        return useSyncedValues() ? syncedCustomLatitude : STORE.customLatitude.get();
    }

    private static double clampLatitude(double value) {
        return Math.max(0.0, Math.min(90.0, value));
    }

    public static void setSeasonalDaylight(boolean value) {
        if (useSyncedValues()) {
            return;
        }
        STORE.seasonalDaylight.set(value);
        STORE.saveToFile();
        reload();
    }

    public static void setLatitudePreset(String presetId) {
        if (useSyncedValues()) {
            return;
        }
        STORE.latitudePreset.set(presetId);
        STORE.saveToFile();
        reload();
    }

    public static void setCustomLatitude(double value) {
        value = clampLatitude(value);
        if (useSyncedValues()) {
            return;
        }
        STORE.customLatitude.set(value);
        STORE.saveToFile();
        reload();
    }

    public static void saveStore() {
        STORE.saveToFile();
    }

    public static String latitudePresetId() {
        return presetSource();
    }

    public static double customLatitude() {
        return clampLatitude(customLatitudeSource());
    }

    /**
     * Applies config values received from the server. On a dedicated client
     * the synced values override the local file for the session; on an
     * integrated server the local file stays authoritative.
     */
    public static void applyServerSync(boolean daylight, String presetId, double customLatitude) {
        boolean singleplayer = FMLEnvironment.dist == Dist.CLIENT
                && Minecraft.getInstance().getSingleplayerServer() != null;
        clientSynced = !singleplayer;
        syncedDaylight = daylight;
        syncedPresetId = presetId;
        syncedCustomLatitude = customLatitude;
        reload();
    }

    /** Called when a player leaves a world; local file values apply again. */
    public static void onClientLogout() {
        clientSynced = false;
        reload();
    }

    /**
     * Re-reads config/solsticecycle.json from disk and applies the values.
     * Used by the {@code /solsticecycle reload} command.
     *
     * @return true if the file existed and was loaded
     */
    public static boolean reloadFromFile() {
        boolean loaded = STORE.loadFromFile();
        reload();
        return loaded;
    }

    public static java.nio.file.Path configPath() {
        return CONFIG_PATH;
    }

    /** Snapshot of the current effective values for the sync payload. */
    public static org.sreeion.solsticecycle.network.ConfigSyncPayload syncPayload() {
        return new org.sreeion.solsticecycle.network.ConfigSyncPayload(
                seasonalDaylight, latitudePresetId(), customLatitude());
    }
}
