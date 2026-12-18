package com.xxttcrystal.cube_tale_dimensional_rescue.api;

import com.xxttcrystal.cube_tale_magic_lib.api.attribute.PlayerAttributeModifiers;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public record CharacterDefinition(Component name, Component description, @Nullable ResourceLocation icon,
                                  List<ItemStack> startingItems, List<StartingSpell> startingSpells,
                                  List<PlayerAttributeModifiers.Entry> initialAttributes,
                                  Predicate<CharacterEligibility> available) {
    public CharacterDefinition {
        name = Objects.requireNonNull(name).copy();
        description = Objects.requireNonNull(description).copy();
        startingItems = startingItems.stream().map(ItemStack::copy).toList();
        if (startingItems.stream().anyMatch(ItemStack::isEmpty)) throw new IllegalArgumentException("Empty starting item");
        startingSpells = List.copyOf(startingSpells);
        var spellIds = new HashSet<ResourceLocation>();
        for (StartingSpell spell : startingSpells) {
            if (!spellIds.add(spell.id())) throw new IllegalArgumentException("Duplicate starting spell " + spell.id());
        }
        initialAttributes = List.copyOf(initialAttributes);
        Objects.requireNonNull(available);
    }

    public CharacterDefinition(Component name, Component description, @Nullable ResourceLocation icon,
                               List<ItemStack> startingItems, List<StartingSpell> startingSpells,
                               List<PlayerAttributeModifiers.Entry> initialAttributes) {
        this(name, description, icon, startingItems, startingSpells, initialAttributes, player -> true);
    }

    @Override
    public List<ItemStack> startingItems() { return startingItems.stream().map(ItemStack::copy).toList(); }

    public record StartingSpell(ResourceLocation id, int level) {
        public StartingSpell {
            Objects.requireNonNull(id);
            if (level < 1) throw new IllegalArgumentException("A starting spell requires a positive level");
        }
    }
}
