package net.simpleraces.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.procedures.race.WarlockRaceMechanics;

@EventBusSubscriber(modid = SimpleracesMod.MODID, value = Dist.CLIENT)
public final class WarlockWhispersSoundHandler {
    private static WhispersInstance active;

    private WarlockWhispersSoundHandler() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            stopActive();
            return;
        }

        boolean shouldPlay = WarlockRaceMechanics.isHarvestReady(minecraft.player);
        if (!shouldPlay) {
            stopActive();
        } else if (active == null || active.isStopped()) {
            active = new WhispersInstance();
            minecraft.getSoundManager().play(active);
        }
    }

    private static void stopActive() {
        if (active != null) {
            active.stopSound();
            active = null;
        }
    }

    private static final class WhispersInstance extends AbstractTickableSoundInstance {
        private WhispersInstance() {
            super(SimpleracesMod.WARLOCK_WHISPERS.get(), SoundSource.PLAYERS, RandomSource.create());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.65f;
            this.pitch = 1.0f;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public void tick() {
            var player = Minecraft.getInstance().player;
            if (player == null || !WarlockRaceMechanics.isHarvestReady(player)) {
                stop();
            }
        }

        private void stopSound() {
            stop();
        }
    }
}
