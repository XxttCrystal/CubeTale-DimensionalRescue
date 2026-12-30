package com.xxttcrystal.cube_tale_dimensional_rescue.item;

import com.mojang.serialization.Codec;
import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import java.util.function.Supplier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Vanilla arrow/ammo/enchantment semantics. The bow marks each shot before it enters the level. */
public final class EmpressBow extends BowItem {
    private static final DeferredRegister<AttachmentType<?>> DATA =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DimensionalRescue.MOD_ID);
    private static final Supplier<AttachmentType<Boolean>> STYX_ARROW = DATA.register("styx_arrow",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).sync(ByteBufCodecs.BOOL).build());

    public EmpressBow() { super(RescueItems.weaponProperties().durability(384)); }

    static void register(IEventBus bus) { DATA.register(bus); }

    @Override protected Projectile createProjectile(Level level, LivingEntity owner, ItemStack weapon,
                                                    ItemStack ammo, boolean critical) {
        Projectile arrow = super.createProjectile(level, owner, weapon, ammo, critical);
        arrow.setData(STYX_ARROW, true);
        return arrow;
    }

    public static boolean isStyxArrow(Projectile arrow) {
        return Boolean.TRUE.equals(arrow.getExistingDataOrNull(STYX_ARROW));
    }
}
