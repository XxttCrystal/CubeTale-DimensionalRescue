package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_magic_content.registry.ContentSpells;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.CharacterDefinition;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers;
import com.xxttcrystal.cube_tale_magic_lib.api.form.FormDefinition;
import com.xxttcrystal.cube_tale_magic_lib.api.form.FormPassive;
import com.xxttcrystal.cube_tale_magic_lib.api.form.PlayerForms;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

final class CharacterSmokeFixtures {
    static final String MOD_ID = "cube_tale_rescue_smoke";
    static final ResourceLocation CHARACTER = id("scout");
    static final ResourceLocation SECOND_CHARACTER = id("warder");
    static final ResourceLocation UNAVAILABLE = id("unavailable");
    static final ResourceLocation FORM = id("tide");
    static final ResourceLocation ALTERNATE = id("stone");
    static final List<String> PASSIVE_EVENTS = new ArrayList<>();
    static int passiveTicks;

    private CharacterSmokeFixtures() {}

    static void register(IEventBus bus) {
        var characters = DeferredRegister.create(Characters.KEY, MOD_ID);
        characters.register(CHARACTER.getPath(), () -> new CharacterDefinition(Component.literal("Smoke Scout"),
                Component.literal("A development fixture with supplies, a spell and extra health."), null,
                List.of(new ItemStack(Items.PRISMARINE_SHARD, 3)),
                List.of(new CharacterDefinition.StartingSpell(ContentSpells.RIPPLE.getId(), 2)),
                List.of(health(8)), context -> !context.worldName().startsWith("empty-character-")));
        characters.register(SECOND_CHARACTER.getPath(), () -> new CharacterDefinition(Component.literal("Smoke Warder"),
                Component.literal("A defensive rescue vanguard carrying prismarine crystals, healing magic and vanguard resilience."), null,
                List.of(new ItemStack(Items.PRISMARINE_CRYSTALS, 2), new ItemStack(Items.SHIELD)),
                List.of(new CharacterDefinition.StartingSpell(ContentSpells.HEALING.getId(), 1)),
                List.of(health(12), new PlayerAttributeModifiers.Entry(Attributes.MOVEMENT_SPEED, -0.05,
                        AttributeModifier.Operation.ADD_MULTIPLIED_BASE)),
                context -> !context.worldName().startsWith("empty-character-")));
        characters.register(UNAVAILABLE.getPath(), () -> new CharacterDefinition(Component.literal("Unavailable"),
                Component.empty(), null, List.of(), List.of(), List.of(), player -> false));
        characters.register(bus);
        var forms = DeferredRegister.create(PlayerForms.KEY, MOD_ID);
        forms.register(FORM.getPath(), () -> new FormDefinition(Component.literal("Tide"), Component.empty(), null,
                List.of(new FormPassive() {
                    @Override public void onActivate(ServerPlayer player, Activation reason) { PASSIVE_EVENTS.add(reason.name()); }
                    @Override public void onTick(ServerPlayer player) { passiveTicks++; }
                    @Override public void onRemove(ServerPlayer player, Removal reason) { PASSIVE_EVENTS.add(reason.name()); }
                }), List.of(health(6)), List.of(new FormDefinition.Skill(ContentSpells.HEALING.getId(), 2))));
        forms.register(ALTERNATE.getPath(), () -> new FormDefinition(Component.literal("Stone"), Component.empty(),
                null, List.of(), List.of(health(3)), List.of()));
        forms.register(bus);
    }

    private static PlayerAttributeModifiers.Entry health(double amount) {
        return new PlayerAttributeModifiers.Entry(Attributes.MAX_HEALTH, amount, AttributeModifier.Operation.ADD_VALUE);
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MOD_ID, path); }
}
