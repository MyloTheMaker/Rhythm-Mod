package dev.rhythmmod.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Puts a pose onto the player model. Arms and head follow the body, and everything follows the feet, so leaning and spinning stay in one piece. */
public final class Poses {
    private static final float RAD = (float) Math.PI / 180;

    public static void reset(PlayerModel<?> m) {
        for (ModelPart p : new ModelPart[]{m.head, m.hat, m.body, m.jacket, m.rightArm, m.leftArm, m.rightSleeve, m.leftSleeve, m.rightLeg, m.leftLeg, m.rightPants, m.leftPants}) p.resetPose();
    }

    private static Matrix4f turn(Matrix4f m, float[] r) { return m.rotateZYX(r[2] * RAD, r[1] * RAD, r[0] * RAD); }

    private static void set(ModelPart p, Matrix4f m) {
        Vector3f t = m.getTranslation(new Vector3f()), r = m.getEulerAnglesZYX(new Vector3f());
        p.setPos(t.x, t.y, t.z);
        p.setRotation(r.x, r.y, r.z);
    }

    /** x to the player's right, y up (the model has both the other way round) */
    static Matrix4f root(Anim.Pose o) {
        float[] r = o.get("root");
        return turn(new Matrix4f().translate(-r[3], 24 - r[4], r[5]), r).translate(0, -24, 0);
    }

    public static boolean apply(PlayerModel<?> m, LivingEntity e) {
        Performers.P p = Performers.of(e.getUUID());
        if (p == null) return false;
        apply(m, Performers.pose(p, Session.beatOf(e.getUUID())));
        return true;
    }
    static void apply(PlayerModel<?> m, Anim.Pose o) {
        Matrix4f root = root(o), body = turn(new Matrix4f(root).translate(0, 12, 0), o.get("body")).translate(0, -12, 0);
        set(m.body, body);
        limb(m.head, body, 0, 0, o.get("head"));
        limb(m.rightArm, body, -5, 2, o.get("right_arm"));
        limb(m.leftArm, body, 5, 2, o.get("left_arm"));
        limb(m.rightLeg, root, -1.9f, 12, o.get("right_leg"));
        limb(m.leftLeg, root, 1.9f, 12, o.get("left_leg"));
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }
    private static void limb(ModelPart p, Matrix4f parent, float x, float y, float[] v) { set(p, turn(new Matrix4f(parent).translate(x - v[3], y - v[4], v[5]), v)); }
    private Poses() {}
}
