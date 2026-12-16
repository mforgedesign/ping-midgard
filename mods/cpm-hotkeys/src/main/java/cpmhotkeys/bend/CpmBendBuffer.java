package cpmhotkeys.bend;

import com.tom.cpl.render.VertexBuffer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * CPM draws a part's cubes through its own VertexBuffer, in the frame of its own MatrixStack (the model root).
 * This takes each quad back to the vanilla part's pixel frame, bends it and passes the pieces on.
 */
public final class CpmBendBuffer implements VertexBuffer {
    private final VertexBuffer out;
    private final Bend.Part part;
    private final Matrix4f m, inv;
    private final Matrix3f n, invN;

    private final float[][] quad = new float[4][9];
    private final float[][] rgba = new float[4][4];
    private int count;
    private float x, y, z, u, v, nx, ny = 1, nz, r = 1, g = 1, b = 1, a = 1;
    private final Vector3f tmp = new Vector3f();

    public CpmBendBuffer(VertexBuffer out, Bend.Part part, Matrix4f partMatrix) {
        this.out = out;
        this.part = part;
        this.m = new Matrix4f(partMatrix);
        this.inv = new Matrix4f(partMatrix).invert();
        this.n = new Matrix3f();
        partMatrix.get3x3(this.n);
        this.invN = new Matrix3f(this.n).invert();
    }

    @Override
    public VertexBuffer pos(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
        return this;
    }

    @Override
    public VertexBuffer tex(float u, float v) {
        this.u = u;
        this.v = v;
        return this;
    }

    @Override
    public VertexBuffer color(float r, float g, float b, float a) {
        this.r = r;
        this.g = g;
        this.b = b;
        this.a = a;
        return this;
    }

    @Override
    public VertexBuffer normal(float x, float y, float z) {
        this.nx = x;
        this.ny = y;
        this.nz = z;
        return this;
    }

    @Override
    public void endVertex() {
        float[] q = quad[count];
        inv.transformPosition(x, y, z, tmp);
        q[0] = tmp.x * 16f;
        q[1] = tmp.y * 16f;
        q[2] = tmp.z * 16f;
        q[3] = u;
        q[4] = v;
        invN.transform(nx, ny, nz, tmp);
        q[5] = tmp.x;
        q[6] = tmp.y;
        q[7] = tmp.z;
        q[8] = count;
        float[] c = rgba[count];
        c[0] = r;
        c[1] = g;
        c[2] = b;
        c[3] = a;
        if (++count == 4) {
            count = 0;
            Bend.quad(part, quad, this::emit);
        }
    }

    private void emit(float px, float py, float pz, float pu, float pv, float qx, float qy, float qz, int k) {
        m.transformPosition(px / 16f, py / 16f, pz / 16f, tmp);
        out.pos(tmp.x, tmp.y, tmp.z);
        float[] c = rgba[k];
        out.color(c[0], c[1], c[2], c[3]);
        out.tex(pu, pv);
        n.transform(qx, qy, qz, tmp);
        if (tmp.lengthSquared() > 1e-12f) tmp.normalize();
        out.normal(tmp.x, tmp.y, tmp.z);
        out.endVertex();
    }

    @Override
    public void finish() {
        out.finish();
    }
}
