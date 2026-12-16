package net.simpleraces.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.effect.ModEffects;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Universal client-side surreal distortion animation for entities afflicted by
 * Star Sickness (subtle creeping sway) and Star Lunacy at 8 stacks (dramatic
 * skyward lean, asymmetric twist, and elastic warp that works safely on every
 * vanilla and modded entity model via balanced PoseStack push/pop).
 */
@EventBusSubscriber(modid = SimpleracesMod.MODID, value = Dist.CLIENT)
public final class StarLunacyClientRenderer {
    private static final ThreadLocal<Deque<Integer>> PUSHED_ENTITIES = ThreadLocal.withInitial(ArrayDeque::new);

    private StarLunacyClientRenderer() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        MobEffectInstance lunacy = entity.getEffect(ModEffects.STAR_LUNACY);
        MobEffectInstance sickness = entity.getEffect(ModEffects.STAR_SICKNESS);
        if (lunacy == null && sickness == null) {
            return;
        }

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        PUSHED_ENTITIES.get().push(entity.getId());

        float t = (entity.tickCount + event.getPartialTick()) * 0.25F;
        // Attenuate angles slightly on colossal bosses so they never clip underground
        float height = Math.max(0.6F, entity.getBbHeight());
        float sizeGuard = Mth.clamp(2.2F / Math.max(1.2F, height), 0.35F, 1.0F);
        float pivotY = height * 0.48F;

        if (lunacy != null) {
            // Smooth ease-in/ease-out envelope at the edges of the lunacy effect
            float env = Math.min(1.0F, lunacy.getDuration() / 8.0F);
            float strength = env * sizeGuard;

            float rollZ = (Mth.sin(t * 2.1F) * 24.0F + Mth.cos(t * 3.7F) * 8.0F) * strength;
            float leanBackX = (-22.0F + Mth.sin(t * 2.8F) * 9.0F) * strength;
            float yawWobble = Mth.sin(t * 1.9F) * 16.0F * strength;

            float sx = 1.0F + Mth.sin(t * 3.2F) * 0.16F * strength;
            float sy = 1.0F + Mth.cos(t * 2.7F) * 0.13F * strength;
            float sz = 1.0F - Mth.sin(t * 2.9F) * 0.14F * strength;
            float floatY = (0.06F + 0.05F * Mth.sin(t * 2.4F)) * strength;

            pose.translate(0.0D, pivotY + floatY, 0.0D);
            pose.mulPose(Axis.YP.rotationDegrees(yawWobble));
            pose.mulPose(Axis.ZP.rotationDegrees(rollZ));
            pose.mulPose(Axis.XP.rotationDegrees(leanBackX));
            pose.scale(sx, sy, sz);
            pose.translate(0.0D, -pivotY, 0.0D);
            return;
        }

        // Subtle creeping mental sway for 1..7 stacks of Star Sickness
        int stacks = Math.min(8, sickness.getAmplifier() + 1);
        float ratio = (stacks / 8.0F) * sizeGuard;
        float swayZ = Mth.sin(t * 1.3F + entity.getId()) * 6.5F * ratio;
        float tiltX = -4.5F * ratio;

        pose.translate(0.0D, pivotY, 0.0D);
        pose.mulPose(Axis.ZP.rotationDegrees(swayZ));
        pose.mulPose(Axis.XP.rotationDegrees(tiltX));
        pose.translate(0.0D, -pivotY, 0.0D);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderLivingPost(RenderLivingEvent.Post<?, ?> event) {
        Deque<Integer> stack = PUSHED_ENTITIES.get();
        if (!stack.isEmpty() && stack.peek() == event.getEntity().getId()) {
            stack.pop();
            event.getPoseStack().popPose();
            if (stack.isEmpty()) {
                PUSHED_ENTITIES.remove();
            }
        }
    }
}
