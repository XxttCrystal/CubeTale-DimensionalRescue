package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.StariverPassives.Weapon;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.CastMode;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.Spell;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellCastContext;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellProperties;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.TargetRule;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class StariverTestSkills {
    private static final DeferredRegister<Spell> SPELLS = DeferredRegister.create(Spells.REGISTRY_KEY, CharacterSmokeFixtures.MOD_ID);
    static final DeferredHolder<Spell, Spell> NEXT = skill("next_weapon", player -> StariverPassives.castInSequence(player, weapon -> {}));
    static final DeferredHolder<Spell, Spell> CURRENT = skill("current_weapon", player -> StariverPassives.castInSequence(player, weapon -> {}));
    static final DeferredHolder<Spell, Spell> FIXED = skill("fixed_sword", player -> {
        StariverPassives.switchTo(player, Weapon.SWORD);
        StariverPassives.activateCurrent(player);
    });
    private StariverTestSkills() {}
    static void register(IEventBus bus) { SPELLS.register(bus); }
    private static DeferredHolder<Spell, Spell> skill(String id, Consumer<ServerPlayer> resolve) {
        return SPELLS.register(id, () -> new Spell(SpellProperties.builder(CastMode.INSTANT).manaCost(1).noBook().build()) {
            @Override public TargetRule targetRule() { return TargetRule.NONE; }
            @Override public void onResolve(SpellCastContext context) {
                if (context.caster() instanceof ServerPlayer player) resolve.accept(player);
            }
        });
    }
}
