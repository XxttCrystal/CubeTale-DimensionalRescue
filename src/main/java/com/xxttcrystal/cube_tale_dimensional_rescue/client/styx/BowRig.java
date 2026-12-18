package com.xxttcrystal.cube_tale_dimensional_rescue.client.styx;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Third-person bow and hands share one coordinate system, in model pixels. */
final class BowRig {
    // Centre of the wrapped riser (node 13), below the arrow shelf in stage.bin.
    static final float GRIP_X=-.34f, GRIP_Y=-1.16f;
    static final float PALM=8.35f, END=10;
    final Matrix4f bow;
    final float turn;
    final Arm push, draw;

    BowRig(float side,float yaw,float pitch,float drop,float raise,float pull,
           boolean giant,float size,Vector3f nock) {
        float angle=.69f+.78f*pull;
        turn=yaw+side*angle;
        float spread=5.65f;
        float x=side*spread*(float)Math.cos(angle);
        float z=-spread*(float)Math.sin(angle);
        // Let the shoulders follow elevation slightly without rotating the hips.
        float tilt=1.45f*(float)Math.sin(pitch);
        Vector3f front=new Vector3f(x,tilt,z), rear=new Vector3f(-x,-tilt,-z);
        // Lift, push the riser towards the sight line, then anchor by the cheek.
        float lift=pitch+.48f*(1-raise);
        bow=new Matrix4f().rotateX(lift).rotateZ(side*(giant?.29f:.105f))
                .rotateY((float)Math.PI/2).rotateX((float)Math.PI).scale(size,size,size*side)
                .translate(-GRIP_X,-GRIP_Y,0);
        Vector3f delta=bow.transformPosition(nock);
        var grip=new Vector3f(-side*(2.65f+.96f*pull),-.78f,-7.75f-2.15f*raise-2.78f*pull)
                .rotateX(lift);
        // G and G + delta must both be reachable. Move the whole weapon when
        // aiming steeply or drawing a short string, never detach either hand.
        fit(grip,front,new Vector3f(rear).sub(delta));
        bow.translateLocal(grip);
        Vector3f tail=new Vector3f(grip).add(delta);
        push=arm(front,grip,new Vector3f(side,.85f,0).rotateX(lift),PALM,yaw,drop);
        draw=arm(rear,tail,new Vector3f(-side,-.36f,1.04f).rotateX(lift),END,yaw,drop);
        bow.translateLocal(0,drop+1.85f,-.35f).rotateLocalY(yaw);
    }

    private static void fit(Vector3f grip,Vector3f front,Vector3f back) {
        float a=PALM-.05f,b=END-.05f;
        if(grip.distance(front)>a)grip.sub(front).normalize(a).add(front);
        if(grip.distance(back)<=b)return;
        grip.sub(back).normalize(b).add(back);
        if(grip.distance(front)<=a)return;
        // Both constraints active: choose the closest point on the intersection circle.
        Vector3f axis=new Vector3f(back).sub(front);
        float d=axis.length(),along=(a*a-b*b+d*d)/(2*d);
        axis.div(d);
        grip.sub(front);
        grip.fma(-grip.dot(axis),axis).normalize((float)Math.sqrt(Math.max(0,a*a-along*along)));
        grip.fma(along,axis).add(front);
    }

    record Arm(Vector3f shoulder,Vector3f rotation,float pivot,float bend) {}

    private static Arm arm(Vector3f shoulder,Vector3f contact,Vector3f pole,float length,
                           float yaw,float drop) {
        Vector3f aim=contact.sub(shoulder);
        float span=aim.length();
        aim.div(span);
        pole.fma(-pole.dot(aim),aim);
        if(pole.lengthSquared()<1e-6f)pole.set(0,1,0).cross(aim);
        pole.normalize();
        float half=(float)Math.acos(Math.min(1,span/length));
        Vector3f upper=new Vector3f(aim).mul((float)Math.cos(half)).fma((float)Math.sin(half),pole);
        Vector3f axis=pole.cross(aim,new Vector3f()).normalize();
        var basis=new Matrix3f().setColumn(0,axis).setColumn(1,upper)
                .setColumn(2,axis.cross(upper,new Vector3f())).rotateLocalY(yaw);
        // ModelPart reconstructs Rz * Ry * Rx. Use the matrix directly: the
        // bundled Quaternionf getter does not round-trip that order here.
        Vector3f angles=basis.getEulerAnglesZYX(new Vector3f());
        shoulder.add(0,drop+1.85f,-.35f).rotateY(yaw);
        return new Arm(shoulder,angles,length/2,2*half);
    }
}
