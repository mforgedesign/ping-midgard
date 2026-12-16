package cpmhotkeys.bend;

import java.util.IdentityHashMap;
import java.util.Map;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Emotecraft limb bends without bendy-lib (which has no 1.21.4 build). playerAnimator already computes the bend of
 * each limb and of the torso; nothing draws it. This class holds the bends of the player model being rendered and
 * deforms its quads the way bendy-lib does.
 *
 * The deformation is ported from bendy-lib's IBendable.applyBend (MIT, Copyright (c) 2022 KosmX): the half of the
 * box on the bend side turns rigidly around the box centre, and both halves are sheared so they meet at the middle.
 * Quads are cut at every pixel along the limb so the shear stays smooth, which bendy-lib gets by building one quad
 * per texel.
 */
public final class Bend {
    private Bend() {}

    /** One bendable box, in the part's own pixel coordinates (Minecraft's y points down). */
    public static final class Part {
        final boolean limb;      // limbs bend towards +y (Direction.UP in bendy-lib), the torso towards -y (DOWN)
        final float dy;          // the bend direction's y: +1 limb, -1 torso
        final Vector3f c;        // box centre: the pivot of the rigid half
        final Vector3f dirU;     // normal of the plane along the limb that holds the bend axis
        final Quaternionf rot;   // the rigid half's rotation
        final float baseY, otherY, half, tanHalf, minY, maxY;

        Part(boolean limb, float axis, float angle, float x0, float y0, float z0, float x1, float y1, float z1) {
            this.limb = limb;
            this.dy = limb ? 1f : -1f;
            this.c = new Vector3f((x0 + x1) / 2f, (y0 + y1) / 2f, (z0 + z1) / 2f);
            // (cos a, 0, sin a) turned by the direction's rotation: identity for UP, a half turn about x for DOWN.
            Vector3f a = new Vector3f((float) Math.cos(axis), 0f, (float) (limb ? Math.sin(axis) : -Math.sin(axis)));
            this.rot = new Quaternionf().rotationAxis(angle, a.x, a.y, a.z);
            Vector3f u = new Vector3f(0f, dy, 0f).cross(a);
            this.dirU = u.lengthSquared() > 1e-8f ? u.normalize() : new Vector3f(0f, 0f, 1f);
            this.baseY = limb ? y1 : y0;   // the end that turns rigidly: hand/foot for limbs, chest for the torso
            this.otherY = limb ? y0 : y1;
            this.half = (dy * y1 - dy * y0) / 2f;
            this.tanHalf = (float) Math.tan(angle / 2f);
            this.minY = y0;
            this.maxY = y1;
        }

        /** Whether the slab around y belongs to the rigid half. */
        boolean rigid(float y) {
            return Math.abs(dy * (y - baseY)) < Math.abs(dy * (y - otherY));
        }

        /** Bends p (pixels) in place; rigid says which half's formula to use. */
        void bend(Vector3f p, boolean rigid) {
            float dist = dirU.x * (p.x - c.x) + dirU.y * (p.y - c.y) + dirU.z * (p.z - c.z);
            float s = tanHalf * (limb ? -dist : dist);
            if (rigid) {
                float dfb = Math.min(dy * (p.y - baseY), 0f);   // past the box end the shear stays at its end value (0)
                p.y += dy * (-dfb / half * s);
                p.sub(c).rotate(rot).add(c);
            } else {
                float dfo = Math.max(dy * (p.y - otherY), 0f);
                p.y += dy * (-dfo / half * s);
            }
        }
    }

    /** What to do with one ModelPart (or CPM part) and everything drawn under it. */
    public static final class Entry {
        public final Part part;      // null when only the torso's rigid turn applies
        public final boolean upper;  // head and arms ride along when the torso bends

        Entry(Part part, boolean upper) {
            this.part = part;
            this.upper = upper;
        }
    }

    private static final Map<Object, Entry> PARTS = new IdentityHashMap<>();
    /** The torso bend's rigid turn, in the model root's block coordinates, or null. */
    private static Quaternionf torso;
    public static final float TORSO_PIVOT_Y = 6f / 16f;

    public static boolean active() {
        return !PARTS.isEmpty();
    }

    public static Entry get(Object key) {
        return key == null || PARTS.isEmpty() ? null : PARTS.get(key);
    }

    public static Quaternionf torso() {
        return torso;
    }

    public static void clear() {
        PARTS.clear();
        torso = null;
        pecas = null;
    }

    /** Head, body, right and left arm, right and left leg of the player being drawn, for the armour to copy. */
    private static Entry[] pecas;

    public static void lembrar(Object head, Object body, Object rightArm, Object leftArm, Object rightLeg, Object leftLeg) {
        pecas = new Entry[] {get(head), get(body), get(rightArm), get(leftArm), get(rightLeg), get(leftLeg)};
    }

    /** The armour's own parts take the bends of the body under them, in the same order as {@link #lembrar}. */
    public static void armadura(Object... partes) {
        if (pecas == null) {
            return;
        }
        for (int i = 0; i < pecas.length; i++) {
            if (pecas[i] != null) {
                PARTS.put(partes[i], pecas[i]);
            }
        }
    }

    /** Starts a new player: drops the previous one's bends. */
    public static void begin() {
        clear();
    }

    static boolean bends(float angle) {
        return Math.abs(angle) > 1e-4f && Float.isFinite(angle);
    }

    public static void limb(Object key, float axis, float angle, float x0, float y0, float z0, float x1, float y1, float z1, boolean upper) {
        if (key == null) return;
        Part p = bends(angle) ? new Part(true, axis, angle, x0, y0, z0, x1, y1, z1) : null;
        if (p != null || (upper && torso != null)) PARTS.put(key, new Entry(p, upper));
    }

    public static void torso(Object key, float axis, float angle) {
        if (key == null || !bends(angle)) return;
        PARTS.put(key, new Entry(new Part(false, axis, angle, -4, 0, -2, 4, 12, 2), false));
        // The old bendy-lib renderer turned head and arms with the chest: about (0, 6px, 0) in the root frame.
        float a = -axis;
        torso = new Quaternionf().rotationAxis(angle, (float) Math.cos(a), 0f, (float) Math.sin(a));
    }

    /** The head and arms have no bend of their own; they still need an entry to ride along with the torso. */
    public static void upper(Object key) {
        if (key != null && torso != null && !PARTS.containsKey(key)) PARTS.put(key, new Entry(null, true));
    }

    /** Registers another object (e.g. CPM's stand-in part) under the same entry. */
    public static void alias(Object from, Object to) {
        Entry e = get(from);
        if (e != null && to != null) PARTS.putIfAbsent(to, e);
    }

    /** Puts e's bend, without the torso turn, under key (the turn is applied once, further up). */
    public static void bendOnly(Object key, Entry e) {
        if (key == null || e == null) return;
        if (e.part == null) PARTS.remove(key);
        else PARTS.put(key, e.upper ? new Entry(e.part, false) : e);
    }

    /** A child part (outer layer) that bends with its parent but never turns on its own. */
    public static void child(Object parent, Object child) {
        Entry e = get(parent);
        if (e != null && e.part != null && child != null) PARTS.putIfAbsent(child, new Entry(e.part, false));
    }

    // ---------------------------------------------------------------- quads

    /** Receives the cut and bent quads, positions and normals still in the part's pixel frame. */
    public interface Sink {
        void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz, int k);
    }

    private static final int MAX_SLABS = 48;

    /**
     * Cuts the quad q (4 vertices of {x,y,z,u,v,nx,ny,nz}, part pixels) into slabs along y and bends each slab.
     * Every output polygon goes out as quads; k is the input vertex whose other attributes (colour, light...) to use.
     */
    public static void quad(Part part, float[][] q, Sink out) {
        float lo = Float.POSITIVE_INFINITY, hi = Float.NEGATIVE_INFINITY;
        for (float[] v : q) {
            lo = Math.min(lo, v[1]);
            hi = Math.max(hi, v[1]);
        }
        float[] cuts = cuts(part, lo, hi);
        float[][] poly = q;
        int n = 4;
        float prev = Float.NEGATIVE_INFINITY;
        for (int i = 0; i <= cuts.length; i++) {
            float next = i < cuts.length ? cuts[i] : Float.POSITIVE_INFINITY;
            float[][] slab = clip(poly, n, prev, next);
            if (slab != null) {
                float mid = Float.isInfinite(prev) ? (Float.isInfinite(next) ? (lo + hi) / 2 : next - 0.5f)
                        : Float.isInfinite(next) ? prev + 0.5f : (prev + next) / 2;
                emit(part, slab, part.rigid(mid), out);
            }
            prev = next;
        }
    }

    private static float[] cuts(Part part, float lo, float hi) {
        float eps = 1e-3f;
        if (hi - lo < eps) return new float[0];
        float step = 1f;
        if ((hi - lo) / step > MAX_SLABS) step = (hi - lo) / MAX_SLABS;
        float[] tmp = new float[MAX_SLABS + 3];
        int m = 0;
        boolean centre = false;
        float cy = part.c.y;
        for (float y = (float) Math.ceil((lo + eps) / step) * step; y < hi - eps && m < MAX_SLABS + 1; y += step) {
            if (!centre && cy > lo + eps && cy < hi - eps && cy <= y + eps) {
                if (Math.abs(cy - y) > eps) tmp[m++] = cy;
                centre = true;
            }
            tmp[m++] = y;
        }
        if (!centre && cy > lo + eps && cy < hi - eps) tmp[m++] = cy;
        float[] r = new float[m];
        System.arraycopy(tmp, 0, r, 0, m);
        java.util.Arrays.sort(r);
        return r;
    }

    /** The part of polygon p (n vertices) with lo <= y <= hi, or null if under 3 vertices remain. */
    private static float[][] clip(float[][] p, int n, float lo, float hi) {
        float[][] a = Float.isInfinite(lo) ? p : clipPlane(p, n, lo, true);
        if (a == null) return null;
        float[][] b = Float.isInfinite(hi) ? a : clipPlane(a, a.length, hi, false);
        return b == null || b.length < 3 ? null : b;
    }

    private static float[][] clipPlane(float[][] p, int n, float y, boolean keepAbove) {
        float[][] out = new float[n * 2][];
        int m = 0;
        for (int i = 0; i < n; i++) {
            float[] s = p[i], e = p[(i + 1) % n];
            boolean sin = keepAbove ? s[1] >= y : s[1] <= y;
            boolean ein = keepAbove ? e[1] >= y : e[1] <= y;
            if (sin) out[m++] = s;
            if (sin != ein) {
                float t = (y - s[1]) / (e[1] - s[1]);
                float[] v = new float[s.length];
                for (int j = 0; j < s.length; j++) v[j] = s[j] + (e[j] - s[j]) * t;
                v[1] = y;
                v[8] = s[8];   // attribute source stays the start vertex's
                out[m++] = v;
            }
        }
        if (m < 3) return null;
        float[][] r = new float[m][];
        System.arraycopy(out, 0, r, 0, m);
        return r;
    }

    private static void emit(Part part, float[][] poly, boolean rigid, Sink out) {
        int n = poly.length;
        Vector3f p = new Vector3f();
        Vector3f nr = new Vector3f();
        float[][] bent = new float[n][];
        for (int i = 0; i < n; i++) {
            float[] v = poly[i];
            p.set(v[0], v[1], v[2]);
            part.bend(p, rigid);
            nr.set(v[5], v[6], v[7]);
            if (rigid) nr.rotate(part.rot);
            bent[i] = new float[] {p.x, p.y, p.z, v[3], v[4], nr.x, nr.y, nr.z, v[8]};
        }
        // Fan into quads: (0,1,2,3), (0,3,4,5)...; a leftover triangle repeats its last vertex.
        for (int i = 1; i + 1 < n; i += 2) {
            int i3 = Math.min(i + 2, n - 1);
            put(out, bent[0]);
            put(out, bent[i]);
            put(out, bent[i + 1]);
            put(out, bent[i3]);
        }
    }

    private static void put(Sink out, float[] v) {
        out.vertex(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], (int) v[8]);
    }
}
