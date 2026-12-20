package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.api.CharacterDefinition;
import com.xxttcrystal.cube_tale_dimensional_rescue.api.Characters;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellIcons;
import com.xxttcrystal.cube_tale_magic_lib.item.SpellText;
import com.xxttcrystal.cube_tale_magic_lib.registry.Spells;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

/** Exercises the real pre-world selection screen. No input injection, character commit or world save. */
final class DossierReview {
    private record Preview(ResourceLocation id, List<String> skills) {}
    private static final List<Preview> PREVIEWS = List.of(
            new Preview(Characters.ICE, List.of("frost_chain", "rending_frost", "frost_command", "ice_coffin", "winter_pact")),
            new Preview(Characters.STARIVER, List.of("threefold_rotation", "relic_salvo", "still_clarity", "blade_dance", "unseeing_slashes")),
            new Preview(Characters.WHITE_MAGE, List.of("blade_tempest", "endless_night", "falling_petals", "dragonpiercer", "infinite_blades")),
            new Preview(Characters.EMPTY, List.of()));

    private final Minecraft mc;
    private final BiConsumer<Boolean, String> check;
    private final EditBox search;
    private int index, page = -1;

    DossierReview(Minecraft mc, BiConsumer<Boolean, String> check) {
        this.mc = mc;
        this.check = check;
        search = mc.screen.children().stream().filter(EditBox.class::isInstance)
                .map(EditBox.class::cast).findFirst().orElseThrow();
    }

    private Object field(String name) throws ReflectiveOperationException {
        var f = mc.screen.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(mc.screen);
    }

    @SuppressWarnings("unchecked")
    private void verify(Preview preview) throws ReflectiveOperationException {
        var id = preview.id();
        var role = Characters.REGISTRY.get(id);
        check.accept(id.equals(field("selected")) && (int)field("detailOffset") == 0, id + " reset scroll");
        var method = mc.screen.getClass().getDeclaredMethod("dossierSpells", CharacterDefinition.class);
        method.setAccessible(true);
        var slots = (List<CharacterDefinition.StartingSpell>)method.invoke(mc.screen, role);
        check.accept(slots.stream().map(slot -> slot.id().getPath()).toList().equals(preview.skills()), id + " slot order");
        check.accept(role.startingSpells().isEmpty(), id + " no learned spells");
        for (var slot : slots) {
            var spell = Spells.REGISTRY.get(slot.id());
            check.accept(SpellText.description(spell, SpellText.Values.REGISTERED, null, slot.level())
                    .filter(text -> !text.getString().isBlank()).isPresent(), slot.id() + " description");
            var icon = SpellIcons.texture(spell);
            check.accept(mc.getResourceManager().getResource(icon).isPresent(), slot.id() + " icon " + icon);
        }
    }

    String step() throws ReflectiveOperationException {
        if (index == PREVIEWS.size()) {
            search.setValue("black_dragon_boss");
            check.accept(field("selected") == null, "admin role excluded");
            check.accept(mc.level == null && !mc.mouseHandler.isMouseGrabbed(), "no world or cursor grab");
            return null;
        }
        var preview = PREVIEWS.get(index);
        if (page < 0) {
            search.setValue(preview.id().getPath());
            mc.screen.setFocused(null);
            page = 0;
            return "";
        }
        if (page == 0) verify(preview);
        String label = "dossier-" + preview.id().getPath() + "-" + page;
        if ((int)field("detailOffset") >= (int)field("detailHeight")) {
            index++;
            page = -1;
        } else {
            if (++page > 24) throw new AssertionError("scroll stalled");
            for (int i = 0; i < 5; i++) mc.screen.keyPressed(GLFW.GLFW_KEY_DOWN, 0, 0);
        }
        return label;
    }
}
