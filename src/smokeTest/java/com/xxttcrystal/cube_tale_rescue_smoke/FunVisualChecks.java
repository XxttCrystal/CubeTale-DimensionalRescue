package com.xxttcrystal.cube_tale_rescue_smoke;

import com.xxttcrystal.cube_tale_dimensional_rescue.client.ReaperScene;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.ReaperRenderer;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.Fun10156;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.DeathKnell;
import com.xxttcrystal.cube_tale_dimensional_rescue.client.EclipseSwing;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.ReaperCue;
import com.xxttcrystal.cube_tale_dimensional_rescue.fun.ReaperCue.Kind;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.function.BiConsumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.Screenshot;
import net.minecraft.client.particle.Particle;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Client-side checks only. Observe the actual scene first, then use a separate emitter for the load test. */
final class FunVisualChecks implements net.minecraft.client.sounds.SoundEventListener {
    private int shatters, fades, bells, confirmations;
    private final GhostRenderChecks hands=new GhostRenderChecks();
    private int originalScale=-1;
    private boolean seenRemote, seenNormal, seenReturn, fullNotes, follow, privateEnergy, privateNotes;

    @Override public void onPlaySound(net.minecraft.client.resources.sounds.SoundInstance sound,
                                     net.minecraft.client.sounds.WeighedSoundEvents event,float range) {
        if (sound.getSource()!=net.minecraft.sounds.SoundSource.PLAYERS) return;
        switch (sound.getLocation().getPath()) {
            case "block.amethyst_block.break" -> shatters++;
            case "block.amethyst_block.chime" -> fades++;
            case "block.bell.use" -> bells++;
            case "entity.player.attack.strong" -> confirmations++;
        }
    }

    private final EnumSet<Kind> received=EnumSet.noneOf(Kind.class);
    private final Collection<?> marks, sustained, alive;
    private final Field cue,born,swing;
    private final Map<?,?> attacks;
    private boolean unexpectedLocalStrike,knellStroke;
    private static final String[] SHOTS={"fun-twins","fun-cross","fun-meet","fun-past","fun-rest","fun-fade","fun-end"};
    private static final double[] AT={4.5,7,8.8,11,14,21,26};
    private final double[] sampled=new double[AT.length];
    private final List<Future<?>> writes=new ArrayList<>(AT.length);
    private int nextShot;
    private static final int PROBE=-8000000;
    private long start=-1;
    private boolean started, burst, repeated, ended;
    private Object pairedCut;
    private int peak;

    private static Field read(Class<?> type,String name) throws Exception {
        var field=type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    static Map<?,?> swings() throws Exception {
        return (Map<?,?>)read(EclipseSwing.class,"strokes").get(null);
    }

    FunVisualChecks() throws Exception {
        Minecraft.getInstance().getSoundManager().addListener(this);
        attacks=swings();
        marks=(Collection<?>)read(ReaperScene.class,"marks").get(null);
        sustained=((Map<?,?>)read(ReaperScene.class,"sustained").get(null)).values();
        var emitter=read(ReaperScene.class,"particles").get(null);
        alive=(Collection<?>)read(emitter.getClass(),"live").get(emitter);
        var mark=Class.forName(ReaperScene.class.getName()+"$Mark");
        cue=read(mark,"cue");
        born=read(mark,"born");
        swing=read(mark,"swing");
    }

    // Capture the actual render clock. A server-tick screenshot can miss the impact
    // or capture a duplicate when an input packet lands between two client frames.
    String crossingFrame(Minecraft mc) throws IllegalAccessException {
        if (nextShot>=AT.length || mc.level==null || mc.player==null) return null;
        for (Object mark:marks) {
            var event=(ReaperCue)cue.get(mark);
            if (event.kind()!=Kind.REAP || event.owner()!=mc.player.getId()) continue;
            double age=mc.level.getGameTime()-born.getLong(mark)+mc.getTimer().getGameTimeDeltaPartialTick(false);
            if (age<AT[nextShot]) return null;
            sampled[nextShot]=age;
            // Take the pixels on the render thread but keep PNG compression off the animation clock.
            String shot=SHOTS[nextShot++];
            var target=mc.gameDirectory.toPath().resolve(shot+".png");
            var pixels=Screenshot.takeScreenshot(mc.getMainRenderTarget());
            writes.add(Util.ioPool().submit(()->{
                try (pixels) {pixels.writeToFile(target);}
                return null;
            }));
            return shot;
        }
        return null;
    }

    private int observe(Collection<?> list) throws Exception {
        int probes=0;
        for (Object mark:list) {
            var event=(ReaperCue)cue.get(mark);
            if (event.owner()<=PROBE) probes++;
            else received.add(event.kind());
        }
        return probes;
    }

    // Run during the five-second action lock, clear long before gameplay resumes.
    // Negative probe IDs never count towards coverage of server-sent effects.
    boolean observe(Minecraft mc,int tick,BiConsumer<Boolean,String> check) throws Exception {
        int impulses=observe(marks), loops=observe(sustained);
        hands.observe(mc,tick,check);
        if (tick>=365 && tick<=480) {
            if (originalScale<0) originalScale=mc.options.guiScale().get();
            int scale=tick<381 ? 3 : tick>=450 && tick<466 ? 1 : originalScale;
            if (mc.options.guiScale().get()!=scale) {
                mc.options.guiScale().set(scale);
                mc.resizeDisplay();
            }
        }
        if (tick>507 && tick<547) {
            var notes=DeathKnell.echoes(mc.player);
            fullNotes |= notes!=null && notes.size()==6 && Math.abs(DeathKnell.payout(notes)-190)<.01;
        }
        if (tick>560 && tick<590 && DeathKnell.active(mc.player) && DeathKnell.echoes(mc.player)==null)
            for (var m:sustained) {
                var event=(ReaperCue)cue.get(m);
                follow |= event.kind()==Kind.FIELD && event.owner()==mc.player.getId()
                        && event.from().x>23 && event.from().distanceTo(mc.player.position())<.1;
            }
        if (tick>750 && tick<920 || tick>=1082) {
            for (var other:mc.level.players()) if (other!=mc.player) {
                if (tick<920) {
                    privateNotes |= DeathKnell.active(other) && DeathKnell.echoes(other)==null;
                    continue;
                }
                if (!other.getGameProfile().getName().equals("FunWitness")) continue;
                if (tick<1156 && other.getArmorValue()==0) continue;
                int tint=ReaperRenderer.apparitionTint(other);
                seenNormal |= tick<1100 && tint==-1;
                seenRemote |= tick>1105 && tick<1156 && (tint>>>24)<160 && (tint>>>24)>100;
                privateEnergy |= Fun10156.apparition(other) && Fun10156.energy(other)==0;
                seenReturn |= tick>1180 && tint==-1 && !Fun10156.apparition(other);
            }
        }
        if (tick>=1230 && tick<1254) {
            boolean front=tick<1246;
            mc.options.setCameraType(front ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.FIRST_PERSON);
            mc.options.fov().set(front ? 42 : 70);
        }
        if (tick<300) unexpectedLocalStrike |= attacks.containsKey(mc.player);
        if (tick>=307 && tick<541) knellStroke |= attacks.containsKey(mc.player);
        if (tick>=740 && tick<765 && !received.contains(Kind.MELEE)) {
            for (var other:mc.level.players()) if (other!=mc.player && attacks.containsKey(other)) {
                received.add(Kind.MELEE);
                check.accept(true,"observed peer melee through tracking packet");
            }
        }
        if (tick<193 || tick>=256) {
            peak=Math.max(peak,alive.size());
            return false;
        }
        var world=mc.level.dimension().location();
        Vec3 p=mc.player.position().add(0,0,9);
        long time=mc.level.getGameTime();
        if (!started) {
            start=time;
            started=true;
            int count=marks.size();
            ReaperScene.accept(new ReaperCue(Level.NETHER.location(),PROBE,Kind.LAST,p,p,0));
            check.accept(marks.size()==count,"ignore another dimension");
            ReaperScene.accept(new ReaperCue(world,PROBE,Kind.CHANT,p,p,0));
            for (int i=0;i<6;i++) ReaperScene.accept(new ReaperCue(world,PROBE,Kind.FIELD,p,p,0));
            check.accept(observe(sustained)==1,"six refreshes keep a single dial");
        } else if (!burst && time>=start+5) {
            check.accept(impulses==0,"chant with no matching cast marker disappears");
            burst=true;
            for (int i=0;i<8;i++) {
                var at=p.add((i-3.5)*2.48,0,i%2==0?-1:2);
                ReaperScene.accept(new ReaperCue(world,PROBE-i,Kind.SAVE,at,at,0));
            }
            var left=p.add(-6,0,0);
            var right=p.add(6,0,0);
            // Receive the mirror half first. A second packet must not restart either edge.
            var sparks=(Collection<?>)read(ReaperScene.class,"embers").get(null);
            int before=sparks.size();
            ReaperScene.accept(new ReaperCue(world,PROBE,Kind.REAP,right,p,1));
            pairedCut=marks.stream().reduce((first,last)->last).orElseThrow();
            ReaperScene.accept(new ReaperCue(world,PROBE,Kind.REAP,left,p,0));
            check.accept(observe(marks)==9 && marks.contains(pairedCut),"eight rescues and one paired slash, mirror first");
            var bearer=swing.get(pairedCut);
            check.accept(bearer!=null && read(bearer.getClass(),"origin").get(bearer).equals(right),
                    "one swing starts at the mirror endpoint");
            check.accept(sparks.size()==before,"no early impact sparks when the blades start");
        } else if (burst && !repeated && time>=start+7 && time<start+14) {
            repeated=true;
            ReaperScene.accept(new ReaperCue(world,PROBE,Kind.REAP,p.add(-6,0,0),p,0));
            check.accept(observe(marks)==9 && marks.contains(pairedCut),"late arm preserves original crossing time");
            pairedCut=null;
        } else if (!ended && time>=start+45) {
            ended=true;
            check.accept(impulses==0 && loops==0 && alive.isEmpty(),"overlap and stale sustained cues fully expired");
        }
        return burst && time-start>=9 && time-start<13;
    }

    void verify(Minecraft mc,BiConsumer<Boolean,String> check) throws Exception {
        mc.getSoundManager().removeListener(this);
        hands.verify(check);
        check.accept(originalScale==mc.options.guiScale().get(),"echo review restores GUI scale");
        check.accept(fullNotes,"owner receives six echoes and the exact 190 preview");
        check.accept(follow,"post-finale field follows the new x position without resurrecting the HUD");
        check.accept(privateNotes,"observer sees field without receiving private echo breakdown");
        check.accept(seenNormal && seenRemote && seenReturn,"remote armored wearer goes opaque, spectral, opaque");
        check.accept(privateEnergy,"observer sees ghost form without receiving numeric energy");
        check.accept(bells>=8 && confirmations>=6,"spawn, six swings, final bell and confirmed hits "+bells+" / "+confirmations);
        check.accept(shatters==1 && fades==4,"client received one wall break and four range chimes: "+shatters+" / "+fades);
        for (var job:writes) job.get();
        check.accept(ended && repeated,"overlap inspection completed");
        check.accept(nextShot==AT.length && sampled[0]<7 && sampled[1]<9 && sampled[3]<14,
                "first-person approach, contact, overlap, exit and fade at "+java.util.Arrays.toString(sampled));
        check.accept(sampled[4]>=14 && sampled[4]<17 && sampled[5]>=21 && sampled[5]<25 && sampled[6]>=26 && sampled[6]<28,
                "mirror visible beyond the edges, then fades out");
        var typeSwing=swing.getType();
        FunSwingChecks.verify(typeSwing,mc,check);
        var alpha=typeSwing.getDeclaredMethod("opacity",double.class);
        var flight=typeSwing.getDeclaredMethod("bladeTime",double.class);
        alpha.setAccessible(true);
        flight.setAccessible(true);
        boolean held=true,continuous=true;
        float previous=1;
        double progress=0;
        for (int i=0;i<=112;i++) {
            double age=i/4.;
            float opacity=(float)alpha.invoke(null,age);
            held &= age<=14 ? opacity==1 : opacity<previous && opacity>=0;
            previous=opacity;
            if (age<=14) {
                double now=(double)flight.invoke(null,age);
                continuous &= age<=2 ? now==0 : now>progress && now<=1;
                progress=now;
            }
        }
        check.accept(held && previous==0,"full opacity through follow-through, then monotone fade to zero");
        check.accept(continuous && progress==1 && (double)flight.invoke(null,7d)==.5,
                "edges wait for the wind-up and still intersect on tick seven");
        var offset=ReaperScene.class.getDeclaredMethod("reapOffset",double.class,double.class);
        offset.setAccessible(true);
        for (double reach:new double[]{2.6,5,24}) {
            double prev=Double.NEGATIVE_INFINITY;
            boolean crosses=true;
            for (int i=-28;i<=28;i++) {
                double v=(double)offset.invoke(null,reach,i/28.);
                crosses &= v>prev && Math.signum(v)==Math.signum(i);
                if (Math.abs(i)==28) crosses &= Math.abs(Math.abs(v)-reach)<1.e-8;
                prev=v;
            }
            check.accept(crosses,"single midpoint crossing and full follow-through at reach "+reach);
        }
        check.accept(!unexpectedLocalStrike,"non-slash skill swings do not start a melee trail");
        check.accept(knellStroke,"bell slash animates the local scythe");
        var missing=EnumSet.complementOf(received);
        check.accept(missing.isEmpty(),"client received "+received.size()+" real effect kinds, missing "+missing);
        check.accept(peak<=288 && (peak>0 || mc.options.particles().get()==ParticleStatus.MINIMAL),
                "peak live vanilla particles during play "+peak);

        var type=read(ReaperScene.class,"particles").get(null).getClass();
        var make=type.getDeclaredConstructor();
        make.setAccessible(true);
        Object emitter=make.newInstance();
        var begin=type.getDeclaredMethod("begin",long.class);
        var emit=type.getDeclaredMethod("cue",ReaperCue.class);
        var clear=type.getDeclaredMethod("clear");
        begin.setAccessible(true);
        emit.setAccessible(true);
        clear.setAccessible(true);
        var live=(Collection<?>)read(type,"live").get(emitter);
        var option=mc.options.particles();
        var saved=option.get();
        var world=mc.level.dimension().location();
        // Passage can return just before this client tick, ahead of the interpolated camera.
        Vec3 eye=mc.getCameraEntity()==mc.player && mc.options.getCameraType().isFirstPerson()
                ? mc.player.getEyePosition() : mc.gameRenderer.getMainCamera().getPosition();
        Vec3 near=eye.add(0,0,8), far=eye.add(0,0,60);
        try {
            option.set(ParticleStatus.ALL);
            begin.invoke(emitter,1L);
            for (Kind k:EnumSet.of(Kind.IMPACT,Kind.SLASH,Kind.REAP))
                emit.invoke(emitter,new ReaperCue(world,1,k,near,near.add(1,0,2),1));
            check.accept(live.isEmpty(),"flying and swept blades leave the vanilla particle engine alone");
            emit.invoke(emitter,new ReaperCue(world,1,Kind.GHOST,eye,eye,1));
            check.accept(live.isEmpty(),"camera exclusion at point blank");
            emit.invoke(emitter,new ReaperCue(world,1,Kind.LAST,far,far,1));
            check.accept(live.isEmpty(),"no vanilla particles beyond 32 blocks");

            for (Kind kind:EnumSet.of(Kind.SHATTER,Kind.FADE)) {
                emit.invoke(emitter,new ReaperCue(world,1,kind,near,near.add(0,0,-1),0));
                check.accept(!live.isEmpty() && live.size()<16,"small terminal burst "+kind+" size "+live.size());
                clear.invoke(emitter);
                begin.invoke(emitter,1L);
            }
            long tick=2;
            for (var setting:ParticleStatus.values()) {
                clear.invoke(emitter);
                option.set(setting);
                int budget=switch (setting) {
                    case ALL -> 72;
                    case DECREASED -> 26;
                    case MINIMAL -> 0;
                };
                boolean bounded=true;
                int first=0, max=0;
                for (int step=0;step<8;step++,tick++) {
                    begin.invoke(emitter,tick);
                    int before=live.size();
                    for (int i=0;i<8;i++) {
                        begin.invoke(emitter,tick);
                        emit.invoke(emitter,new ReaperCue(world,10+i,Kind.SAVE,near,near,0));
                    }
                    if (step==0) first=live.size();
                    max=Math.max(max,live.size());
                    bounded &= live.size()-before<=budget;
                }
                check.accept(first==budget && bounded,setting+" eight simultaneous casts, first tick "+first);
                check.accept(max<=4*budget && max>=3*budget,setting+" peak live with repeated bursts "+max);
                if (!live.isEmpty()) {
                    var handle=live.iterator().next();
                    var particle=(Particle)read(handle.getClass(),"particle").get(handle);
                    Vec3 camera=(Vec3)read(type,"eye").get(emitter);
                    particle.setPos(camera.x,camera.y,camera.z);
                    begin.invoke(emitter,tick++);
                    check.accept(!particle.isAlive() && !live.contains(handle),setting+" remove a particle that enters the camera");
                    var other=live.iterator().next();
                    var second=(Particle)read(other.getClass(),"particle").get(other);
                    clear.invoke(emitter);
                    check.accept(live.isEmpty() && !second.isAlive(),setting+" cleanup removes engine particles");
                }
            }
        } finally {
            option.set(saved);
            clear.invoke(emitter);
        }
        check.accept(option.get()==saved,"original particle setting restored");
    }
}
