package cpmhotkeys.bend;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Wraps the VertexConsumer a vanilla ModelPart (and its children) draws into. Vertices arrive already moved by the
 * PoseStack; this takes them back to the part's pixel frame, bends each quad and moves the pieces back out.
 */
public final class BendingConsumer implements VertexConsumer {
    private final VertexConsumer out;
    private final Bend.Part part;
    private final Matrix4f pose, inv;
    private final Matrix3f normal, invNormal;

    private final float[][] quad = new float[4][9];
    private final int[] color = new int[4], overlay = new int[4], light = new int[4];
    private int count;
    // vertex being built through the chained calls
    private boolean open;
    private float cx, cy, cz, cu, cv, cnx, cny, cnz;
    private int cColor = -1, cOverlay, cLight;

    private final Vector3f tmp = new Vector3f();

    public BendingConsumer(VertexConsumer out, Bend.Part part, Matrix4f pose, Matrix3f normal) {
        this.out = out;
        this.part = part;
        this.pose = new Matrix4f(pose);
        this.inv = new Matrix4f(pose).invert();
        this.normal = new Matrix3f(normal);
        this.invNormal = new Matrix3f(normal).invert();
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        closeOpen();
        push(x, y, z, color, u, v, overlay, light, nx, ny, nz);
    }

    private void push(float x, float y, float z, int c, float u, float v, int ov, int li, float nx, float ny, float nz) {
        float[] q = quad[count];
        inv.transformPosition(x, y, z, tmp);
        q[0] = tmp.x * 16f;
        q[1] = tmp.y * 16f;
        q[2] = tmp.z * 16f;
        q[3] = u;
        q[4] = v;
        invNormal.transform(nx, ny, nz, tmp);
        q[5] = tmp.x;
        q[6] = tmp.y;
        q[7] = tmp.z;
        q[8] = count;
        color[count] = c;
        overlay[count] = ov;
        light[count] = li;
        if (++count == 4) {
            count = 0;
            Bend.quad(part, quad, this::emit);
        }
    }

    private void emit(float x, float y, float z, float u, float v, float nx, float ny, float nz, int k) {
        pose.transformPosition(x / 16f, y / 16f, z / 16f, tmp);
        float px = tmp.x, py = tmp.y, pz = tmp.z;
        normal.transform(nx, ny, nz, tmp);
        if (tmp.lengthSquared() > 1e-12f) tmp.normalize();
        out.addVertex(px, py, pz, color[k], u, v, overlay[k], light[k], tmp.x, tmp.y, tmp.z);
    }

    // ---- chained form (rare for model parts, kept so nothing is lost)

    private void closeOpen() {
        if (open) {
            open = false;
            push(cx, cy, cz, cColor, cu, cv, cOverlay, cLight, cnx, cny, cnz);
        }
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        closeOpen();
        open = true;
        cx = x;
        cy = y;
        cz = z;
        cColor = -1;
        cu = cv = 0;
        cOverlay = 0;
        cLight = 0;
        cnx = 0;
        cny = 1;
        cnz = 0;
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        cColor = (a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        cu = u;
        cv = v;
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        cOverlay = (u & 0xFFFF) | (v & 0xFFFF) << 16;
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        cLight = (u & 0xFFFF) | (v & 0xFFFF) << 16;
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        cnx = x;
        cny = y;
        cnz = z;
        closeOpen();   // normal is the last call of a model vertex
        return this;
    }
}
