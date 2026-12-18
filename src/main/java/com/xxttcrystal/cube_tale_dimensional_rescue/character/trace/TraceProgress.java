package com.xxttcrystal.cube_tale_dimensional_rescue.character.trace;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** One wallet per player. A node's original payment doubles as its ownership record. */
record TraceProgress(int balance, Map<ResourceLocation, Map<String, Integer>> characters) {
    static final TraceProgress EMPTY = new TraceProgress(0, Map.of());
    static final Codec<Map<String, Integer>> PAYMENTS = Codec.unboundedMap(Codec.STRING, Codec.intRange(1, Integer.MAX_VALUE));
    static final Codec<TraceProgress> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("balance").forGetter(TraceProgress::balance),
            Codec.unboundedMap(ResourceLocation.CODEC, PAYMENTS).fieldOf("characters").forGetter(TraceProgress::characters)
    ).apply(i, TraceProgress::new));

    TraceProgress {
        if (balance < 0) throw new IllegalArgumentException("Negative trace balance");
        characters = Map.copyOf(characters);
    }

    Map<String, Integer> paid(ResourceLocation role) { return characters.getOrDefault(role, Map.of()); }

    TraceProgress transact(ResourceLocation role, TraceTree.Node node, boolean refund) {
        var changes = new HashMap<>(paid(role));
        int next;
        if (refund) next = Math.addExact(balance, changes.remove(node.id()));
        else {
            changes.put(node.id(), node.cost());
            next = balance - node.cost();
        }
        var updated = new HashMap<>(characters);
        if (changes.isEmpty()) updated.remove(role);
        else updated.put(role, Map.copyOf(changes));
        return new TraceProgress(next, updated);
    }
}
