package org.sreeion.solsticecycle;

import com.mojang.logging.LogUtils;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.sreeion.solsticecycle.client.SolsticeCycleConfigScreen;
import org.sreeion.solsticecycle.command.ConfigCommand;
import org.sreeion.solsticecycle.network.ConfigSyncPayload;
import org.slf4j.Logger;

@Mod(Main.MODID)
public class Main {
    public static final String MODID = "solsticecycle";
    private static final Logger LOGGER = LogUtils.getLogger();

    public Main(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.SERVER, Config.SPEC);

        modEventBus.addListener(this::registerPayloads);
        // Config events are registered manually: @EventBusSubscriber's bus
        // attribute is deprecated since 1.21.1.
        modEventBus.addListener(net.neoforged.fml.event.config.ModConfigEvent.Loading.class, Config::onLoad);
        modEventBus.addListener(net.neoforged.fml.event.config.ModConfigEvent.Reloading.class, Config::onLoad);
        modEventBus.addListener(net.neoforged.fml.event.config.ModConfigEvent.Unloading.class, Config::onLoad);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.event.RegisterCommandsEvent event) ->
                        ConfigCommand.register(event.getDispatcher()));

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ModLoadingContext.get().registerExtensionPoint(IConfigScreenFactory.class,
                    () -> (container, parent) -> SolsticeCycleConfigScreen.create(parent));
        }

        LOGGER.info("Solstice Cycle loaded");
    }

    private void registerPayloads(final RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        ConfigSyncPayload.register(registrar);
    }

    private void onPlayerLogin(final PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, new ConfigSyncPayload(
                    Config.seasonalDaylight,
                    Config.latitudePresetId(),
                    Config.customLatitude()));
        }
    }
}
