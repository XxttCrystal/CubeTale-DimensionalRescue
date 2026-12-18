package com.xxttcrystal.cube_tale_rescue_smoke;

import static com.xxttcrystal.cube_tale_dimensional_rescue.ice.IceSkills.*;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellIndicator;
import com.xxttcrystal.cube_tale_magic_lib.api.spell.SpellTarget;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellClientConfig;
import com.xxttcrystal.cube_tale_magic_lib.client.spell.SpellPreviewClient;
import java.util.function.BiConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/** Exercise the same toggle, slot state, charge and mana gates that the world renderer consumes. */
final class IceRangeChecks {
    private Boolean previous;
    private ParticleStatus savedParticles;
    private int last = -1;
    private int age;

    static int slot(int step) {
        return switch (step) {
            case 42, 43 -> 0;
            case 44 -> 1;
            case 45, 46, 47, 48, 49 -> 2;
            case 50, 51 -> 4;
            default -> 3;
        };
    }

    void restore(Minecraft mc) {
        if (previous == null) return;
        if (previous != SpellClientConfig.showDefaultIndicators()) SpellClientConfig.setShowDefaultIndicators(previous);
        previous = null;
        if (savedParticles != null) mc.options.particles().set(savedParticles);
        if (mc.player != null) mc.player.input.shiftKeyDown = false;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }

    void enable(Minecraft mc) {
        if (previous != null) return;
        previous = SpellClientConfig.showDefaultIndicators();
        SpellClientConfig.setShowDefaultIndicators(true);
        mc.gui.getChat().clearMessages(false);
    }

    void tick(Minecraft mc, int step, BiConsumer<Boolean,String> check) {
        if (step == 53 && savedParticles == null) {
            mc.setScreen(null);
            mc.player.input.shiftKeyDown = false;
            savedParticles = mc.options.particles().get();
            mc.options.particles().set(ParticleStatus.MINIMAL);
            check.accept(mc.options.particles().get() == ParticleStatus.MINIMAL, "minimum particles set");
        }
        if (step < 39 || step > 52) return;
        enable(mc);
        if (step != last) {
            last = step;
            age = 0;
            mc.options.setCameraType(step >= 44 && step <= 49 || step == 41
                    ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        }
        mc.player.input.shiftKeyDown = step == 41 || step == 43 || step == 49;
        ++age;
        if (step == 52 && age == 4) mc.setScreen(new InventoryScreen(mc.player));
        if (age != 9) return;
        var preview = SpellPreviewClient.current().orElse(null);
        if (step >= 51) {
            check.accept(preview == null, step == 51 ? "insufficient mana hides pact" : "inventory hides range");
            if (step == 52) {
                check.accept(mc.screen instanceof InventoryScreen, "totem inventory opened");
                var lines = mc.player.getMainHandItem().getTooltipLines(Item.TooltipContext.of(mc.level),mc.player,TooltipFlag.NORMAL);
                String text = String.join(" ",lines.stream().map(net.minecraft.network.chat.Component::getString).toList());
                check.accept(text.contains("35%") && text.contains("100%") && !text.contains("%%")
                        && !text.contains("cube_tale_dimensional_rescue.frost_totem."), "localized totem help " + text);
            }
            return;
        }
        check.accept(preview != null && preview.spell() == ORDER.get(slot(step)).get(),
                "selected spell preview " + (preview == null ? "absent" : preview.spell().id()));
        var areas = preview.areas();
        var rule = preview.spell().targetRule(mc.player, preview.formIndex());
        switch (step) {
            case 39 -> check.accept(areas.size()==1 && areas.getFirst().indicator().shape()==SpellIndicator.Shape.VOLUME
                    && Math.abs(areas.getFirst().feet().z - mc.player.getZ() - 2) < .01, "actual statue footprint");
            case 40 -> check.accept(areas.size()==1 && areas.getFirst().indicator().argb()==0xCBFF626B,
                    "blocked statue placement is red");
            case 41 -> check.accept(areas.size()==1 && areas.getFirst().indicator().shape()==SpellIndicator.Shape.RING
                    && areas.getFirst().feet().distanceToSqr(mc.player.position()) < .01, "totem is self only");
            case 42, 43 -> {
                check.accept(preview.target() instanceof SpellTarget.EntityTarget && areas.size()==2,
                        "tether and landing");
                check.accept(areas.getFirst().indicator().radius()==(step==42?42:64), "correct chain reach");
                check.accept(areas.getLast().indicator().shape()==SpellIndicator.Shape.CIRCLE
                        && areas.getLast().feet().z - mc.player.getZ() > (step==42 ? 1 : 5), "safe chain destination");
            }
            case 44 -> check.accept(rule.indicators().stream().anyMatch(i -> i.shape()==SpellIndicator.Shape.CONE
                    && i.radius()==7.5f && i.width()==180), "slash semicircle");
            case 45,46,47,48 -> {
                int index = step - 45;
                check.accept(areas.size()==2 && Math.abs(areas.getFirst().feet().z-mc.player.getZ()
                        - new int[]{1,2,3,5}[index]) < .01, "summon location from synchronized count");
                var area=areas.getLast().indicator();
                check.accept(area.radius()==4.5f && (index < 2 ? area.shape()==SpellIndicator.Shape.CONE && area.width()==180
                        : area.shape()==SpellIndicator.Shape.CIRCLE), "entry arc / circle");
            }
            case 49 -> {
                var lanes = areas.stream().filter(a -> a.indicator().shape()==SpellIndicator.Shape.LINE).toList();
                check.accept(lanes.size()==4 && lanes.stream().allMatch(a -> a.feet().z < mc.player.getZ()-1.6),
                        "four independent charge origins");
                check.accept(lanes.stream().anyMatch(a -> a.indicator().radius()==12)
                        && lanes.stream().anyMatch(a -> a.indicator().radius()<7), "wall shortens only affected lanes");
            }
            case 50 -> {
                check.accept(preview.target() instanceof SpellTarget.EntityTarget && areas.getFirst().indicator().radius()==64
                        && rule.indicators().stream().anyMatch(i -> i.shape()==SpellIndicator.Shape.TETHER),
                        "pact selects a partner, no false global AOE radius");
                SpellClientConfig.setShowDefaultIndicators(false);
                check.accept(SpellPreviewClient.current().isEmpty(), "toggle off removes all placements");
                SpellClientConfig.setShowDefaultIndicators(true);
            }
        }
    }
}
