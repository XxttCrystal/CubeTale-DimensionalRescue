package com.xxttcrystal.cube_tale_dimensional_rescue.client.trace;

import static com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TraceService.text;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.CharacterGui;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.CharacterGui.ArcaneButton;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.menu.EndMargin;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TraceEffect;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TracePackets;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TracePackets.Snapshot;
import com.xxttcrystal.cube_tale_dimensional_rescue.character.trace.TraceTree.Node;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementWidgetType;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

public final class TraceScreen extends Screen {
    private static final int GOLD = 0xFFF2CD6D, MINT = 0xFF7FE8D6, SOFT = 0xFFC6BADC, WHITE = 0xFFFFF4D6;
    private static final Map<ResourceLocation, String> HISTORY = new HashMap<>();
    private int top, frameY, frameBottom;
    private String changedId;
    private long changedAt;
    private boolean refunded;
    private long animationTime;
    private double motion;
    private float phase;
    private final List<Link> links = new ArrayList<>();
    private record Link(String id, int left, int right) {}

    private Snapshot state;
    private Node selected;
    private Button action;
    private int left, right, bottom;
    private double originX, originY, scale, fit, halfWidth, halfHeight, centreX, centreY;
    private boolean dragging, pending, released, pointerMoved;

    TraceScreen(Snapshot snapshot) {
        super(text("title"));
        state = snapshot;
        selected = snapshot.tree().node(HISTORY.get(snapshot.role()));
        if (selected == null) selected = snapshot.tree().nodes().stream().filter(Node::major).findFirst()
                .orElse(snapshot.tree().nodes().stream().findFirst().orElse(null));
        var key = TraceClient.OPEN.getKey();
        released = key.getType() != InputConstants.Type.KEYSYM || key.getValue() < 0
                || !InputConstants.isKeyDown(net.minecraft.client.Minecraft.getInstance().getWindow().getWindow(), key.getValue());
    }

    static void clearHistory() { HISTORY.clear(); }

    public Snapshot snapshot() { return state; }

    void update(Snapshot next) {
        if (!next.role().equals(state.role())) { onClose(); return; }
        boolean layoutChanged = !state.tree().nodes().equals(next.tree().nodes());
        if (!layoutChanged) {
            for (Node n : next.tree().nodes()) {
                if (owned(n) == next.paid().containsKey(n.id())) continue;
                changedId = n.id();
                refunded = owned(n);
                changedAt = Util.getMillis();
                break;
            }
        } else changedId = null;
        state = next;
        pending = false;
        if (selected != null) selected = next.tree().node(selected.id());
        if (selected == null) selected = next.tree().nodes().stream().findFirst().orElse(null);
        if (layoutChanged) rebuildWidgets();
        else updateAction();
    }

    @Override protected void init() {
        int panel = Math.min(width - 16, Math.max(280, (int)(height * 1.22)));
        left = (width - panel) / 2;
        right = left + panel;
        frameY = height < 260 ? 15 : 21;
        frameBottom = height - (height < 260 ? 29 : 35);
        top = frameY + 40;
        bottom = frameBottom - 40;
        dragging = false;
        int actionY = frameBottom + 5;
        action = addRenderableWidget(new ArcaneButton(right - 124, actionY, 124, 20, Component.empty(),
                "btn_confirm", "btn_confirm_hover", "btn_confirm_disabled", 12, b -> transact()));
        addRenderableWidget(new ArcaneButton(left, actionY, 78, 20, Component.translatable("gui.back"),
                "btn_leave", "btn_leave_hover", "btn_leave", 6, b -> onClose()));
        var xs = state.tree().nodes().stream().mapToInt(Node::x).summaryStatistics();
        var ys = state.tree().nodes().stream().mapToInt(Node::y).summaryStatistics();
        if (xs.getCount() > 0) {
            halfWidth = (xs.getMax() - xs.getMin()) * 2.0 + 18;
            halfHeight = (ys.getMax() - ys.getMin()) * 1.7 + 18;
            fit = Math.min(1.6, Math.min((panel - 24) / (2 * halfWidth), (bottom - top - 4) / (2 * halfHeight)));
            scale = fit;
            centreX = (xs.getMax() + xs.getMin()) / 2.0;
            centreY = (ys.getMax() + ys.getMin()) / 2.0;
            originX = (left + right) / 2.0;
            originY = (top + bottom) / 2.0;
        }
        updateAction();
    }

    private int x(Node n) { return (int)Math.round(originX + (n.x() - centreX) * 4 * scale); }
    private int y(Node n) { return (int)Math.round(originY + (n.y() - centreY) * 3.4 * scale); }
    private boolean owned(Node n) { return state.paid().containsKey(n.id()); }
    private boolean inside(double x, double y) { return x >= left + 10 && x < right - 10 && y >= top && y < bottom; }
    private Node hit(double mx, double my) {
        if (!inside(mx, my)) return null;
        for (Node n : state.tree().nodes())
            if (Math.abs(mx - x(n)) <= 13 * scale && Math.abs(my - y(n)) <= 13 * scale) return n;
        return null;
    }

    private void select(Node node) {
        selected = node;
        HISTORY.put(state.role(), node.id());
        if (x(node) < left + 10 + 17 * scale || x(node) > right - 10 - 17 * scale
                || y(node) < top + 17 * scale || y(node) > bottom - 17 * scale) {
            originX += (left + right) / 2.0 - x(node);
            originY += (top + bottom) / 2.0 - y(node);
        }
        updateAction();
    }

    private String reason(Node n) {
        return state.conflict() ? "conflict" : state.tree().rejection(n, state.paid(), state.balance(), owned(n));
    }

    private void updateAction() {
        links.clear();
        action.visible = selected != null;
        if (selected == null) return;
        String reason = reason(selected);
        action.active = !pending && reason.isEmpty();
        action.setMessage(pending ? text("waiting") : reason.equals("poor") ? text("short", selected.cost() - state.balance())
                : !reason.isEmpty() ? text(reason) : owned(selected) ? text("refund", state.paid().get(selected.id()))
                : text("buy", selected.cost()));
    }

    private void transact() {
        if (pending || selected == null || !reason(selected).isEmpty()) return;
        pending = true;
        updateAction();
        PacketDistributor.sendToServer(new TracePackets.Change(state.role(), state.revision(), selected.id(), owned(selected)));
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void mouseMoved(double mx, double my) {
        pointerMoved = true;
    }

    @Override public boolean keyReleased(int key, int scan, int mods) {
        if (TraceClient.OPEN.matches(key, scan)) released = true;
        return super.keyReleased(key, scan, mods);
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (TraceClient.OPEN.matches(key, scan)) {
            if (released) onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (TraceClient.OPEN.matchesMouse(button) && button != 0) { onClose(); return true; }
        if (button == 0 && selected != null) {
            pointerMoved = false;
            if (inside(mx, my)) {
                Node node = hit(mx, my);
                if (node == null) dragging = true;
                else select(node);
                return true;
            }
            if (my >= bottom + 16 && my < bottom + 30) {
                for (Link link : links) if (mx >= link.left && mx < link.right) {
                    select(state.tree().node(link.id));
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging && button == 0) {
            originX += dx;
            originY += dy;
            clampPan();
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (selected == null || !inside(mx, my) || dy == 0) return super.mouseScrolled(mx, my, dx, dy);
        double next = Mth.clamp(scale * Math.pow(1.16, dy), fit * .75, Math.max(2.5, fit * 2));
        originX = mx - (mx - originX) * next / scale;
        originY = my - (my - originY) * next / scale;
        scale = next;
        clampPan();
        return true;
    }

    private void clampPan() {
        double cx = (left + right) / 2.0, cy = (top + bottom) / 2.0;
        originX = Mth.clamp(originX, cx - halfWidth * scale, cx + halfWidth * scale);
        originY = Mth.clamp(originY, cy - halfHeight * scale, cy + halfHeight * scale);
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        motion = minecraft.options.screenEffectScale().get();
        animationTime = motion == 0 ? 0 : Util.getMillis();
        phase = motion == 0 ? 1 : Mth.clamp((animationTime - changedAt) / 550f, 0f, 1f);
        EndMargin.paint(g);
        int panel = right - left;
        g.drawCenteredString(font, title, width / 2, frameY - 12, WHITE);
        g.fill(left + 8, frameY + 7, right - 8, top, 0xFF161128);
        g.fill(left + 8, bottom, right - 8, frameBottom - 7, 0xFF161128);
        g.fill(left + 8, top - 2, right - 8, top - 1, 0xFF7956CC);
        g.fill(left + 8, bottom, right - 8, bottom + 1, 0xFF7956CC);
        CharacterGui.frame(g, left, frameY, panel, frameBottom - frameY);
        CharacterGui.namePlate(g, left + 10, frameY + 9, panel - 20);
        var character = Characters.REGISTRY.get(state.role());
        CharacterGui.drawCharacterIcon(g, character, left + 16, frameY + 15);
        Component points = text("points", state.balance());
        int px = right - 51 - font.width(points);
        g.drawString(font, points, px, frameY + 19, MINT);
        String name = font.plainSubstrByWidth(character == null ? "" : character.name().getString(), Math.max(0, px - left - 44));
        g.drawString(font, name, left + 39, frameY + 14, WHITE);
        g.drawString(font, text("progress", state.paid().size(), state.tree().nodes().size()), left + 39, frameY + 25, SOFT, false);
        // The three sockets mirror the first major node's prerequisites in data order.
        for (Node major : state.tree().nodes()) {
            if (!major.major()) continue;
            for (int i = 0; i < Math.min(3, major.parents().size()); i++) {
                Node parent = state.tree().node(major.parents().get(i));
                if (!owned(parent)) continue;
                String gem = switch (parent.effect()) {
                    case WIND -> "gem_attributes";
                    case EARTH -> "gem_items";
                    default -> "gem_spells";
                };
                g.blitSprite(CharacterGui.sprite(gem), right - 42 + i * 9, frameY + 16, 6, 6);
            }
            break;
        }
        var hint = text("navigate");
        if (panel - 214 > font.width(hint))
            g.drawCenteredString(font, hint, left + (panel - 46) / 2, frameBottom + 11, SOFT);
        g.enableScissor(left + 10, top, right - 10, bottom);
        g.fill(left + 10, top, right - 10, bottom, 0x3408041B);
        if (selected == null) {
            g.drawCenteredString(font, text(state.conflict() ? "conflict" : "empty"), width / 2, height / 2, SOFT);
        } else {
            var edges = new EdgeBatch(g.bufferSource().getBuffer(RenderType.gui()), g.pose().last().pose());
            for (Node child : state.tree().nodes()) {
                for (String id : child.parents()) {
                    Node parent = state.tree().node(id);
                    int color = owned(parent) ? owned(child) ? GOLD : MINT : 0xFF726789;
                    connect(edges, parent, child, color);
                }
            }
            g.flush();
            for (Node n : state.tree().nodes()) drawNode(g, n);
        }
        g.disableScissor();
        if (selected != null) drawDetails(g, mx, my);
        super.render(g, mx, my, partial);
        Node hover = hit(mx, my);
        if (pointerMoved && hover != null && !dragging && hover != selected) {
            g.renderTooltip(font, List.of(label(hover), effect(hover), text(owned(hover) ? "paid" : "cost",
                    state.paid().getOrDefault(hover.id(), hover.cost()))), Optional.empty(), mx, my);
        }
    }

    // GuiGraphics.fill flushes after every quad. Submit all lines, arrows and sparks in one batch.
    private record EdgeBatch(VertexConsumer vertices, Matrix4f pose) {
        void pixel(int x, int y, int radius, int color) {
            int l = x - radius, r = x + radius + 1, t = y - radius, b = y + radius + 1;
            vertices.addVertex(pose, r, b, 0).setColor(color);
            vertices.addVertex(pose, r, t, 0).setColor(color);
            vertices.addVertex(pose, l, t, 0).setColor(color);
            vertices.addVertex(pose, l, b, 0).setColor(color);
        }
    }

    private void connect(EdgeBatch edges, Node parent, Node child, int color) {
        int x0 = x(parent), y0 = y(parent), x1 = x(child), y1 = y(child);
        boolean changing = phase < 1 && child.id().equals(changedId);
        double travel = changing ? (refunded ? 1 - phase : phase) : (animationTime % 1750) / 1750.0;
        if (Math.max(x0, x1) < left || Math.min(x0, x1) > right || Math.max(y0, y1) < top || Math.min(y0, y1) > bottom) return;
        int length = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        // Clip the longer axis before rasterising, including when a long link spans the viewport.
        boolean horizontal = Math.abs(x1 - x0) >= Math.abs(y1 - y0);
        int start = horizontal ? x0 : y0;
        int a = (horizontal ? left : top) - start, b = (horizontal ? right : bottom) - start;
        boolean forward = (horizontal ? x1 : y1) >= start;
        int first = Math.max(0, forward ? a : -b), last = Math.min(length, forward ? b : -a);
        for (int step = first; step <= last; step++) {
            float t = step / (float)Math.max(1, length);
            int x = Math.round(Mth.lerp(t, (float)x0, x1));
            int y = Math.round(Mth.lerp(t, (float)y0, y1));
            int tint = changing ? (t <= travel ? GOLD : MINT) : color;
            if (motion > 0 && owned(parent)) {
                double shine = Math.max(0, 1 - Math.abs(t - travel) * 8);
                tint = blend(tint, WHITE, shine * motion);
                if (shine > .7) edges.pixel(x, y, 1, (tint & 0xFFFFFF) | 0x55000000);
            }
            edges.pixel(x, y, 0, tint);
        }
        if (length > 31 * scale && length >= 18) {
            int mx = (x0 + x1) / 2, my = (y0 + y1) / 2;
            double distance = Math.hypot(x1 - x0, y1 - y0);
            double dx = (x1 - x0) / distance, dy = (y1 - y0) / distance;
            for (int i = -2; i <= 2; i++) {
                double offset = 2 - Math.abs(i) * 1.5;
                int x = mx + (int)Math.round(dx * offset - dy * i);
                int y = my + (int)Math.round(dy * offset + dx * i);
                edges.pixel(x, y, 0, color);
            }
        }
    }

    private static int blend(int a, int b, double t) {
        int r = (int)Mth.lerp(t, a >> 16 & 255, b >> 16 & 255);
        int g = (int)Mth.lerp(t, a >> 8 & 255, b >> 8 & 255);
        int blue = (int)Mth.lerp(t, a & 255, b & 255);
        return 0xFF000000 | r << 16 | g << 8 | blue;
    }

    private void drawNode(GuiGraphics g, Node n) {
        int cx = x(n), cy = y(n);
        if (cx < left - 17 * scale || cx > right + 17 * scale || cy < top - 17 * scale || cy > bottom + 17 * scale) return;
        var frame = owned(n) ? AdvancementWidgetType.OBTAINED : AdvancementWidgetType.UNOBTAINED;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale((float)scale, (float)scale, 1);
        boolean changed = n.id().equals(changedId) && phase < 1;
        double pulse = .5 + .5 * Math.sin(animationTime * .004);
        boolean ready = !owned(n) && reason(n).isEmpty();
        if (changed) {
            float bump = 1 + (float)(Math.sin(phase * Math.PI) * .21 * motion * (refunded ? -1 : 1));
            g.pose().scale(bump, bump, 1);
            int alpha = (int)((1 - phase) * 230 * motion);
            int r = 15 + (int)(8 * phase);
            g.renderOutline(-r, -r, 2 * r, 2 * r, (alpha << 24) | ((refunded ? MINT : GOLD) & 0xFFFFFF));
        }
        if (ready || n.major() && owned(n)) {
            int glow = (ready ? MINT : GOLD) & 0xFFFFFF;
            for (int i = 3; i > 0; i--) {
                int alpha = (int)((4 - i) * (11 + 18 * pulse * motion));
                g.renderOutline(-13 - i, -13 - i, 26 + 2 * i, 26 + 2 * i, (alpha << 24) | glow);
            }
        }
        RenderSystem.enableBlend();
        g.blitSprite(frame.frameSprite(n.major() ? AdvancementType.CHALLENGE : AdvancementType.TASK), -13, -13, 26, 26);
        icon(g, n.effect());
        if (!owned(n) && !state.paid().keySet().containsAll(n.parents())) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(-12, -12, 12, 12, 0x690C0A1B);
            g.pose().popPose();
        }
        if (ready || n == selected) {
            int radius = n == selected ? 16 : 14;
            int color = n == selected ? blend(WHITE, GOLD, pulse * .8 * motion) : blend(MINT, WHITE, pulse * .65 * motion);
            for (int dx : new int[]{-1, 1}) for (int dy : new int[]{-1, 1}) {
                int x = dx * radius, y = dy * radius;
                g.fill(x, y, x - dx * 6, y - dy, color);
                g.fill(x, y, x - dx, y - dy * 6, color);
            }
        }
        g.pose().popPose();
    }

    private static void icon(GuiGraphics g, TraceEffect effect) {
        switch (effect) {
            case LIGHT, LIGHTNING, WIND, EARTH -> g.blit(ResourceLocation.fromNamespaceAndPath("cube_tale_magic_lib",
                    "textures/gui/elements/" + effect.getSerializedName() + ".png"), -8, -8, 16, 16, 0, 0, 16, 16, 16, 16);
            case ATTACK, ATTACK_MASTERY -> g.renderItem(Items.IRON_SWORD.getDefaultInstance(), -8, -8);
            case HASTE -> g.renderItem(Items.GOLDEN_SWORD.getDefaultInstance(), -8, -8);
            case EVASION -> g.renderItem(Items.RABBIT_FOOT.getDefaultInstance(), -8, -8);
            case DISTANCE -> g.renderItem(Items.FEATHER.getDefaultInstance(), -8, -8);
            case COUNT -> g.renderItem(Items.LEATHER_BOOTS.getDefaultInstance(), -8, -8);
            case RECHARGE -> g.renderItem(Items.CLOCK.getDefaultInstance(), -8, -8);
            case VITALITY, HEALTH, HEALTH_MASTERY -> g.renderItem(Items.GOLDEN_APPLE.getDefaultInstance(), -8, -8);
            case SPEED -> g.renderItem(Items.SUGAR.getDefaultInstance(), -8, -8);
            case RESISTANCE_MASTERY -> g.renderItem(Items.TOTEM_OF_UNDYING.getDefaultInstance(), -8, -8);
            case HEALING, HEALING_MASTERY -> g.renderItem(Items.GLISTERING_MELON_SLICE.getDefaultInstance(), -8, -8);
            case MANA -> g.renderItem(Items.LAPIS_LAZULI.getDefaultInstance(), -8, -8);
            case BALLISTICS -> g.renderItem(Items.SPECTRAL_ARROW.getDefaultInstance(), -8, -8);
            case FIRE -> g.renderItem(Items.FIRE_CHARGE.getDefaultInstance(), -8, -8);
            case CRITICAL, CRITICAL_MASTERY -> g.renderItem(Items.BLAZE_POWDER.getDefaultInstance(), -8, -8);
            case LIGHT_GAIN, DARK_GAIN, DARK, DARK_PIERCE, DARK_MASTERY -> g.blit(ResourceLocation.fromNamespaceAndPath("cube_tale_magic_lib",
                    "textures/gui/elements/" + (effect == TraceEffect.LIGHT_GAIN ? "light" : "dark") + ".png"),
                    -8, -8, 16, 16, 0, 0, 16, 16, 16, 16);
            case SPELL, SPELL_GAIN, SPELL_MASTERY, POWER, SPELL_CODA, SPELL_SURGE -> g.renderItem(Items.NETHER_STAR.getDefaultInstance(), -8, -8);
            case PROJECTILE, VELOCITY, PRECISION, FOCUS, PIERCE ->
                    g.blit(ResourceLocation.fromNamespaceAndPath("cube_tale_dimensional_rescue",
                            "textures/gui/trace/" + effect.getSerializedName() + ".png"), -8, -8, 0, 0, 16, 16, 16, 16);
        }
    }

    private Component label(Node n) {
        return Component.translatableWithFallback("trace." + state.role().toLanguageKey() + "." + n.id(), n.id());
    }
    private Component effect(Node n) { return text("effect." + n.effect().getSerializedName()); }

    private void drawDetails(GuiGraphics g, int mx, int my) {
        int x = left + 15;
        var name = label(selected);
        g.drawString(font, name, x, bottom + 6, selected.major() ? GOLD : WHITE);
        String status = reason(selected);
        if (status.isEmpty()) status = owned(selected) ? "owned" : "available";
        var statusText = switch (status) {
            case "missing", "poor" -> text("cost", selected.cost());
            case "dependent" -> text("paid", state.paid().get(selected.id()));
            default -> text(status);
        };
        int statusX = right - 15 - font.width(statusText);
        int effectX = x + font.width(name) + 8;
        var effect = effect(selected);
        g.drawString(font, effect, effectX, bottom + 6, MINT);
        if (effectX + font.width(effect) + 6 < statusX)
            g.drawString(font, statusText, statusX, bottom + 6, status.equals("poor") ? 0xFFFF9984 : SOFT);
        List<String> targets = state.tree().dependents(selected.id(), state.paid().keySet());
        var caption = text(targets.isEmpty() ? selected.parents().isEmpty() ? "start" : "parents" : "requires_refund");
        if (targets.isEmpty()) targets = selected.parents();
        g.drawString(font, caption, x, bottom + 19, SOFT);
        x += font.width(caption) + 6;
        links.clear();
        for (String id : targets) {
            Node target = state.tree().node(id);
            var title = label(target);
            int end = x + font.width(title);
            boolean hover = mx >= x && mx < end && my >= bottom + 16 && my < bottom + 30;
            g.drawString(font, title, x, bottom + 19, hover ? WHITE : owned(target) ? GOLD : 0xFFFFA399);
            g.fill(x, bottom + 29, end, bottom + 30, 0xFF8979A8);
            links.add(new Link(id, x, end));
            x = end + 8;
        }
    }
}
