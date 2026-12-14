package org.sreeion.solsticecycle.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.sreeion.solsticecycle.Config;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings screen for Solstice Cycle: quick-pick latitude preset buttons plus a
 * slider for the custom latitude. Registered through NeoForge's
 * {@code IConfigScreenFactory} extension point (shows up as "Config" on the mod list).
 * Changes apply immediately via {@link Config} setters.
 */
public class SolsticeCycleConfigScreen extends Screen {
    private static final int PANEL_WIDTH = 280;
    private static final int BUTTON_HEIGHT = 20;
    private static final int SPACING = 4;

    private final Screen parent;
    private Button daylightButton;
    private Button sunAngleButton;
    private final List<PresetButton> presetButtons = new ArrayList<>();
    private LatitudeSlider latitudeSlider;
    private Button doneButton;

    public SolsticeCycleConfigScreen(Screen parent) {
        super(Component.translatable("solsticecycle.config.title"));
        this.parent = parent;
    }

    public static Screen create(Screen parent) {
        return new SolsticeCycleConfigScreen(parent);
    }

    @Override
    protected void init() {
        // Editing is only allowed inside a singleplayer/LAN-host world: the
        // SERVER spec exists only there. In the main menu and on dedicated
        // servers the screen is read-only.
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.getSingleplayerServer() == null) {
            int cx = this.width / 2;
            boolean inWorld = mc.level != null;
            addRenderableWidget(new StringWidget(cx - 140, 50, 280, 20,
                    Component.translatable(inWorld
                            ? "solsticecycle.config.serverControlled"
                            : "solsticecycle.config.joinWorld"), this.font).alignCenter());
            addRenderableWidget(new StringWidget(cx - 140, 76, 280, 40,
                    Component.translatable(inWorld
                            ? "solsticecycle.config.serverControlledHint"
                            : "solsticecycle.config.joinWorldHint"), this.font).alignCenter());
            addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                    .bounds(cx - 100, this.height / 2 + 30, 200, BUTTON_HEIGHT)
                    .build());
            return;
        }

        int cx = this.width / 2;
        int left = cx - PANEL_WIDTH / 2;
        int y = 40;

        daylightButton = addRenderableWidget(Button.builder(
                        toggleLabel("solsticecycle.config.seasonalDaylight", Config.seasonalDaylight),
                        b -> {
                            Config.setSeasonalDaylight(!Config.seasonalDaylight);
                            refresh();
                        })
                .bounds(left, y, PANEL_WIDTH, BUTTON_HEIGHT)
                .build());
        y += BUTTON_HEIGHT + SPACING;

        sunAngleButton = addRenderableWidget(Button.builder(
                        toggleLabel("solsticecycle.config.seasonalSunAngle", Config.seasonalSunAngle),
                        b -> {
                            Config.setSeasonalSunAngle(!Config.seasonalSunAngle);
                            refresh();
                        })
                .bounds(left, y, PANEL_WIDTH, BUTTON_HEIGHT)
                .build());
        y += BUTTON_HEIGHT + SPACING + 6;

        presetButtons.clear();
        Config.LatitudePreset[] presets = Config.LatitudePreset.values();
        int cols = 2;
        int colWidth = (PANEL_WIDTH - SPACING * (cols - 1)) / cols;
        for (int i = 0; i < presets.length; i++) {
            Config.LatitudePreset preset = presets[i];
            int col = i % cols;
            int row = i / cols;
            PresetButton button = addRenderableWidget(new PresetButton(preset,
                    left + col * (colWidth + SPACING),
                    y + row * (BUTTON_HEIGHT + SPACING),
                    colWidth, BUTTON_HEIGHT));
            presetButtons.add(button);
        }
        int presetRows = (presets.length + cols - 1) / cols;
        y += presetRows * (BUTTON_HEIGHT + SPACING) + 6;

        latitudeSlider = addRenderableWidget(new LatitudeSlider(
                left, y, PANEL_WIDTH, BUTTON_HEIGHT));
        y += BUTTON_HEIGHT + SPACING + 10;

        doneButton = addRenderableWidget(Button.builder(
                        Component.translatable("gui.done"),
                        b -> onClose())
                .bounds(cx - 100, y, 200, BUTTON_HEIGHT)
                .build());

        refresh();
    }

    private void refresh() {
        daylightButton.setMessage(toggleLabel("solsticecycle.config.seasonalDaylight", Config.seasonalDaylight));
        sunAngleButton.setMessage(toggleLabel("solsticecycle.config.seasonalSunAngle", Config.seasonalSunAngle));
        for (PresetButton button : presetButtons) {
            button.updateLabel();
        }
        boolean custom = Config.LatitudePreset.byId(Config.latitudePresetId()) == Config.LatitudePreset.CUSTOM;
        latitudeSlider.active = custom;
        latitudeSlider.updateMessage();
    }

    private static Component toggleLabel(String name, boolean on) {
        return Component.translatable(name)
                .append(": ")
                .append(Component.translatable(on ? "options.on" : "options.off"));
    }

    private static Component presetLabel(Config.LatitudePreset preset) {
        String suffix = preset.degrees() != null ? String.format(" %.2f\u00B0", preset.degrees()) : "";
        Component label = Component.literal(
                        (Config.latitudePresetId().equalsIgnoreCase(preset.id()) ? "\u25B8 " : ""))
                .append(Component.translatable("solsticecycle.preset." + preset.id()))
                .append(suffix);
        return label;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private final class PresetButton extends Button {
        private final Config.LatitudePreset preset;

        PresetButton(Config.LatitudePreset preset, int x, int y, int width, int height) {
            super(x, y, width, height, presetLabel(preset),
                    b -> {
                        Config.setLatitudePreset(preset.id());
                        refresh();
                    }, DEFAULT_NARRATION);
            this.preset = preset;
        }

        void updateLabel() {
            setMessage(presetLabel(preset));
        }
    }

    private final class LatitudeSlider extends AbstractSliderButton {
        LatitudeSlider(int x, int y, int width, int height) {
            super(x, y, width, height, Component.empty(), toSlider(Config.customLatitude()));
        }

        private static double toSlider(double latitude) {
            return (latitude + 90.0) / 180.0;
        }

        @Override
        protected void updateMessage() {
            double latitude = this.value * 180.0 - 90.0;
            setMessage(Component.translatable("solsticecycle.config.customLatitude",
                    String.format("%.1f", latitude)));
        }

        @Override
        protected void applyValue() {
            Config.setCustomLatitude(this.value * 180.0 - 90.0);
        }
    }
}
