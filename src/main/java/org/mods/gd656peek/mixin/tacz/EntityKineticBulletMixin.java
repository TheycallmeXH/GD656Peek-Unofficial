package org.mods.gd656peek.mixin.tacz;

import com.tacz.guns.entity.EntityKineticBullet;
import com.tacz.guns.resource.pojo.data.gun.BulletData;
import com.tacz.guns.resource.pojo.data.gun.GunData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.mods.gd656peek.PeekMath;
import org.mods.gd656peek.ServerConfig;
import org.mods.gd656peek.server.PeekServerRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * When keepFeetStationary is enabled, shifts TaCZ bullet spawn origin laterally to match
 * the player's leaned head position (with collider raycast safety so bullets never wall-clip).
 */
@Mixin(
    value = {EntityKineticBullet.class},
    remap = false
)
public abstract class EntityKineticBulletMixin {
    @Shadow
    private Vec3 startPos;

    @Inject(
        method = "<init>(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/resources/ResourceLocation;ZLcom/tacz/guns/resource/pojo/data/gun/GunData;Lcom/tacz/guns/resource/pojo/data/gun/BulletData;)V",
        at = @At("TAIL")
    )
    private void gd656peek$offsetBulletSpawnOnLean(
        EntityType<? extends Projectile> type,
        Level worldIn,
        LivingEntity throwerIn,
        ItemStack gunItem,
        ResourceLocation ammoId,
        ResourceLocation gunId,
        ResourceLocation gunDisplayId,
        boolean isTracerAmmo,
        GunData gunData,
        BulletData bulletData,
        CallbackInfo ci
    ) {
        if (!ServerConfig.keepFeetStationary || !(throwerIn instanceof ServerPlayer player)) {
            return;
        }
        float lateralOffset = PeekServerRuntime.getCurrentOffset(player);
        if (Math.abs(lateralOffset) <= 0.005F) {
            return;
        }

        Vec3 basis = PeekMath.getOffsetBasisVector(player.getYRot());
        Vec3 fullShift = basis.scale(lateralOffset);
        Vec3 eye = player.getEyePosition();

        // Anti-wallbang raycast: never allow bullet spawn to penetrate a solid wall block
        HitResult hit = worldIn.clip(
            new ClipContext(eye, eye.add(fullShift), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)
        );
        Vec3 safeShift = fullShift;
        if (hit.getType() != HitResult.Type.MISS) {
            double hitDist = eye.distanceTo(hit.getLocation());
            double allowed = Math.max(0.0, hitDist - 0.12);
            double fullLen = fullShift.length();
            if (fullLen > 1.0E-5) {
                safeShift = fullShift.scale(Math.min(1.0, allowed / fullLen));
            }
        }

        if (safeShift.lengthSqr() > 1.0E-6) {
            EntityKineticBullet self = (EntityKineticBullet) (Object) this;
            Vec3 nextPos = self.position().add(safeShift.x, 0.0, safeShift.z);
            self.setPos(nextPos.x, nextPos.y, nextPos.z);
            this.startPos = nextPos;
        }
    }
}
