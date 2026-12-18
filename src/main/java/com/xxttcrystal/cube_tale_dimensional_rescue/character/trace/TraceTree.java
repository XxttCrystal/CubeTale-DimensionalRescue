package com.xxttcrystal.cube_tale_dimensional_rescue.character.trace;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.StringRepresentable;

/** Stable IDs determine progress. Positions are independent of the directed prerequisite graph. */
public final class TraceTree {
    public record Node(String id, int x, int y, TraceEffect effect, boolean major, int cost, List<String> parents) {
        private static final Codec<Integer> AXIS = Codec.intRange(-4096, 4096);
        static final Codec<Node> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Node::id),
                AXIS.fieldOf("x").forGetter(Node::x),
                AXIS.fieldOf("y").forGetter(Node::y),
                StringRepresentable.fromEnum(TraceEffect::values).fieldOf("effect").forGetter(Node::effect),
                Codec.BOOL.optionalFieldOf("major", false).forGetter(Node::major),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("cost", 1).forGetter(Node::cost),
                Codec.STRING.listOf().optionalFieldOf("parents", List.of()).forGetter(Node::parents)
        ).apply(i, Node::new));

        public Node {
            if (!id.matches("[a-z0-9_-]{1,64}") || cost < 1) throw new IllegalArgumentException("Invalid node " + id);
            parents = List.copyOf(parents);
            if (parents.size() != new HashSet<>(parents).size()) throw new IllegalArgumentException("Duplicate parent of " + id);
        }
    }

    public static final Codec<TraceTree> CODEC = Node.CODEC.listOf().fieldOf("nodes")
            .xmap(TraceTree::new, TraceTree::nodes).codec();
    public static final TraceTree EMPTY = new TraceTree(List.of());
    private final List<Node> nodes;
    private final Map<String, Node> index = new LinkedHashMap<>();
    private final Map<String, List<String>> children = new LinkedHashMap<>();

    public TraceTree(List<Node> nodes) {
        if (nodes.size() > 256) throw new IllegalArgumentException("More than 256 trace nodes");
        this.nodes = List.copyOf(nodes);
        var positions = new HashSet<List<Integer>>();
        for (var n : nodes) {
            if (index.put(n.id(), n) != null || !positions.add(List.of(n.x(), n.y())))
                throw new IllegalArgumentException("Duplicate ID or position for " + n.id());
            children.put(n.id(), new ArrayList<>());
        }
        for (var n : nodes) {
            for (String parent : n.parents()) {
                if (!index.containsKey(parent)) throw new IllegalArgumentException("Missing " + parent + " for " + n.id());
                children.get(parent).add(n.id());
            }
        }
        var complete = new HashSet<String>();
        for (var node : nodes) visit(node.id(), new HashSet<>(), complete);
    }

    private void visit(String id, Set<String> path, Set<String> complete) {
        if (complete.contains(id)) return;
        if (!path.add(id)) throw new IllegalArgumentException("Cycle involving " + id);
        for (String parent : node(id).parents()) visit(parent, path, complete);
        path.remove(id);
        complete.add(id);
    }

    public List<Node> nodes() { return nodes; }
    public Node node(String id) { return index.get(id); }

    public boolean valid(Set<String> owned) {
        return owned.stream().allMatch(id -> index.containsKey(id) && owned.containsAll(node(id).parents()));
    }

    public List<String> dependents(String id, Set<String> owned) {
        return children.get(id).stream().filter(owned::contains).toList();
    }

    /** Shared with the screen so disabled actions explain the same rule the server enforces. */
    public String rejection(Node node, Map<String, Integer> paid, int balance, boolean refund) {
        if (node == null || refund != paid.containsKey(node.id())) return "stale";
        if (refund) {
            if (!dependents(node.id(), paid.keySet()).isEmpty()) return "dependent";
            if (balance > Integer.MAX_VALUE - paid.get(node.id())) return "overflow";
        } else {
            if (!paid.keySet().containsAll(node.parents())) return "missing";
            if (balance < node.cost()) return "poor";
        }
        return "";
    }
}
