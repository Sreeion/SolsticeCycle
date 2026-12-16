package org.sreeion.solsticecycle.client;

import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.BooleanControllerBuilder;
import dev.isxander.yacl3.api.controller.CyclingListControllerBuilder;
import dev.isxander.yacl3.api.controller.DoubleSliderControllerBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.sreeion.solsticecycle.Config;

/**
 * YACL-generated settings screen. Registered through NeoForge's
 * {@code IConfigScreenFactory}; options bind straight into {@link Config}
 * setters so the server-sync routing stays intact.
 */
public final class SolsticeCycleConfigScreen {
    private SolsticeCycleConfigScreen() {
    }

    public static Screen create(Screen parent) {
        // YACL allows generateScreen() only once per instance — rebuild each time.
        return build().generateScreen(parent);
    }

    private static YetAnotherConfigLib build() {
        // On a dedicated server the config is server-managed — show it read-only.
        boolean editable = !Config.isServerSynced();

        Option<Boolean> daylight = Option.<Boolean>createBuilder()
                .name(Component.translatable("solsticecycle.config.seasonalDaylight"))
                .description(OptionDescription.createBuilder()
                        .text(Component.translatable("solsticecycle.config.daylightHint"))
                        .build())
                .controller(o -> BooleanControllerBuilder.create(o)
                        .onOffFormatter().coloured(true))
                .binding(true, () -> Config.seasonalDaylight, Config::setSeasonalDaylight)
                .available(editable)
                .build();

        Option<Config.LatitudePreset> preset = Option.<Config.LatitudePreset>createBuilder()
                .name(Component.translatable("solsticecycle.config.latitudePreset"))
                .description(OptionDescription.createBuilder()
                        .text(Component.translatable("solsticecycle.config.presetHint"))
                        .build())
                .controller(o -> CyclingListControllerBuilder.<Config.LatitudePreset>create(o)
                        .values(Config.LatitudePreset.values())
                        .formatValue(SolsticeCycleConfigScreen::presetLabel))
                .binding(Config.LatitudePreset.DEFAULT,
                        () -> Config.LatitudePreset.byId(Config.latitudePresetId()),
                        p -> Config.setLatitudePreset(p.id()))
                .available(editable)
                .build();

        Option<Double> customLatitude = Option.<Double>createBuilder()
                .name(Component.translatable("solsticecycle.config.customLatitudeOption"))
                .description(OptionDescription.createBuilder()
                        .text(Component.translatable("solsticecycle.config.customLatitudeHint"))
                        .build())
                .controller(o -> DoubleSliderControllerBuilder.create(o)
                        .range(0.0, 90.0).step(0.1)
                        .formatValue(v -> Component.literal(String.format("%.1f\u00B0", v))))
                .binding(45.0, Config::customLatitude, Config::setCustomLatitude)
                .available(editable)
                .build();

        ConfigCategory category = ConfigCategory.createBuilder()
                .name(Component.translatable("solsticecycle.config.title"))
                .option(daylight)
                .option(preset)
                .option(customLatitude)
                .build();

        return YetAnotherConfigLib.createBuilder()
                .title(Component.translatable("solsticecycle.config.title"))
                .category(category)
                .save(Config::saveStore)
                .build();
    }

    private static Component presetLabel(Config.LatitudePreset preset) {
        net.minecraft.network.chat.MutableComponent label =
                Component.translatable("solsticecycle.preset." + preset.id());
        return preset.degrees() != null
                ? label.append(Component.literal(String.format(" %.2f\u00B0", preset.degrees())))
                : label;
    }
}
