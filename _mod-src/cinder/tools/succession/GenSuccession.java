import javax.imageio.ImageIO; import java.awt.image.BufferedImage; import java.io.File; import java.util.*;

/** Generates the Ecological Succession edge overlay: LAYERS growth stages (outer edge first), 256x256 each. */
public class GenSuccession {
    static final int N = 256, LAYERS = 8;
    static BufferedImage leaves, flowering, blossom, blossomBase;
    static BufferedImage[] layer = new BufferedImage[LAYERS];
    static List<String> blossomPx = new ArrayList<>();
    static Random rnd = new Random(20261220L);
    static double[][] noise;

    public static void main(String[] a) throws Exception {
        String ref = a[0], out = a[1];
        leaves = ImageIO.read(new File(ref, "azalea_leaves.png"));
        flowering = ImageIO.read(new File(ref, "flowering_azalea_leaves.png"));
        blossom = ImageIO.read(new File(ref, "spore_blossom.png"));
        blossomBase = ImageIO.read(new File(ref, "spore_blossom_base.png"));
        for (int i = 0; i < LAYERS; i++) layer[i] = new BufferedImage(N, N, BufferedImage.TYPE_INT_ARGB);
        noise = valueNoise(N, 5, rnd);

        // 1) leaf clusters, densest at the rim and in the corners
        for (int n = 0; n < 9000; n++) {
            int x = rnd.nextInt(N), y = rnd.nextInt(N);
            double r = rim(x, y);
            double p = smooth(0.86, 1.08, r);
            if (rnd.nextDouble() > p * p) continue;
            int L = stage(r, 0.86);
            leafBlob(L, x, y, 1.6 + rnd.nextDouble() * 2.6);
        }
        // 2) azalea flowers on the leaf mass
        int[][] flowers = {{11, 2}, {1, 7}, {9, 11}}; // 3x3 flower spots in flowering_azalea_leaves (x, y)
        for (int n = 0; n < 2600; n++) {
            int x = rnd.nextInt(N - 3), y = rnd.nextInt(N - 3);
            double r = rim(x + 1, y + 1);
            if (r < 0.90 || rnd.nextDouble() > smooth(0.90, 1.08, r) * 0.28) continue;
            if (!covered(x + 1, y + 1)) continue;
            int[] f = flowers[rnd.nextInt(flowers.length)];
            int L = Math.min(LAYERS - 1, stage(r, 0.86) + 1);
            boolean flip = rnd.nextBoolean();
            for (int dy = 0; dy < 3; dy++) for (int dx = 0; dx < 3; dx++) {
                int c = flowering.getRGB(f[0] + (flip ? 2 - dx : dx), f[1] + dy);
                if ((c >>> 24) != 0 && isPink(c)) put(L, x + dx, y + dy, c);
            }
        }
        // 3) spore blossoms hanging from the top edge (flipped so the stem is at the top) with their leafy base
        int[] bx = {14, 52, 196, 236, 104};
        int[] by = {1, 4, 2, 0, -3};
        for (int i = 0; i < bx.length; i++) {
            int L = i < 4 ? 1 + (i % 2) : 3;
            for (int dy = 0; dy < 16; dy++) for (int dx = 0; dx < 16; dx++) {
                int c = blossomBase.getRGB(dx, dy);
                if ((c >>> 24) != 0) put(L - 1 < 0 ? 0 : L - 1, bx[i] - 8 + dx, by[i] - 9 + dy, c);
            }
            for (int dy = 0; dy < 16; dy++) for (int dx = 0; dx < 16; dx++) {
                int c = blossom.getRGB(dx, 15 - dy);
                if ((c >>> 24) == 0xFF) { put(L, bx[i] - 8 + dx, by[i] + dy, c); blossomPx.add((bx[i] - 8 + dx) + "," + (by[i] + dy) + "," + L); }
            }
        }
        // keep the blossoms in front of leaves that grow in later stages (applied after all leaves exist)
        for (String s : blossomPx) { String[] q = s.split(","); int x = Integer.parseInt(q[0]), y = Integer.parseInt(q[1]), L = Integer.parseInt(q[2]);
            if (x < 0 || y < 0 || x >= N || y >= N) continue; for (int i = L + 1; i < LAYERS; i++) layer[i].setRGB(x, y, 0); }
        // 3a) no floating bits: at every growth stage, small loose pieces (not yet connected to the mass)
        //     wait for the next stage; whatever is still loose after the last stage is removed
        for (int k = 0; k < LAYERS; k++) {
            int[][] comp = new int[N][N];
            int id = 0;
            for (int x = 0; x < N; x++) for (int y = 0; y < N; y++) {
                if (comp[x][y] != 0 || !coveredUpTo(x, y, k)) continue;
                id++;
                List<int[]> pix = new ArrayList<>();
                ArrayDeque<int[]> q = new ArrayDeque<>();
                q.add(new int[]{x, y});
                comp[x][y] = id;
                boolean touchesEdge = false;
                while (!q.isEmpty()) {
                    int[] c = q.poll();
                    pix.add(c);
                    if (c[0] == 0 || c[1] == 0 || c[0] == N - 1 || c[1] == N - 1) touchesEdge = true;
                    for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
                        int nx = c[0] + dx, ny = c[1] + dy;
                        if (nx < 0 || ny < 0 || nx >= N || ny >= N || comp[nx][ny] != 0 || !coveredUpTo(nx, ny, k)) continue;
                        comp[nx][ny] = id;
                        q.add(new int[]{nx, ny});
                    }
                }
                if (touchesEdge || pix.size() >= MIN_PIECE) continue;
                for (int[] c : pix) for (int i = 0; i <= k; i++) {
                    int v = layer[i].getRGB(c[0], c[1]);
                    if ((v >>> 24) == 0) continue;
                    layer[i].setRGB(c[0], c[1], 0);
                    if (k + 1 < LAYERS && (layer[k + 1].getRGB(c[0], c[1]) >>> 24) == 0) layer[k + 1].setRGB(c[0], c[1], v);
                }
            }
        }
        // 3b) shadow rim: empty pixels next to the leaf mass get a soft dark green edge in the neighbour's layer
        int[][] owner = new int[N][N];
        for (int x = 0; x < N; x++) for (int y = 0; y < N; y++) {
            owner[x][y] = -1;
            for (int i = LAYERS - 1; i >= 0; i--) if ((layer[i].getRGB(x, y) >>> 24) != 0) { owner[x][y] = i; break; }
        }
        for (int x = 0; x < N; x++) for (int y = 0; y < N; y++) {
            if (owner[x][y] >= 0) continue;
            int best = -1, n = 0;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int nx = x + d[0], ny = y + d[1];
                if (nx < 0 || ny < 0 || nx >= N || ny >= N || owner[nx][ny] < 0) continue;
                n++;
                best = Math.max(best, owner[nx][ny]);
            }
            if (best >= 0) put(best, x, y, ((n > 1 ? 210 : 150) << 24) | 0x26331A);
        }
        new File(out).mkdirs();
        for (int i = 0; i < LAYERS; i++) ImageIO.write(layer[i], "png", new File(out, "succession_rim_" + i + ".png"));
        // flattened full overlay (all layers) for previews
        BufferedImage all = new BufferedImage(N, N, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < LAYERS; i++) all.getGraphics().drawImage(layer[i], 0, 0, null);
        ImageIO.write(all, "png", new File(out, "succession_rim_full.png"));
    }

    /** 0 in the centre, ~1 at the edge middles, >1 in the corners (superellipse), plus low-frequency noise. */
    static double rim(int x, int y) {
        double u = (x + 0.5 - N / 2.0) / (N / 2.0), v = (y + 0.5 - N / 2.0) / (N / 2.0);
        double p = 2.4;
        double r = Math.pow(Math.pow(Math.abs(u), p) + Math.pow(Math.abs(v), p), 1 / p);
        return r + (noise[Math.floorMod(x, N)][Math.floorMod(y, N)] - 0.5) * 0.22;
    }

    /** Growth stage: outermost leaves appear first (0), inner ones last. */
    static int stage(double r, double inner) {
        double g = (1.08 - r) / (1.08 - inner);
        g += (rnd.nextDouble() - 0.5) * 0.18;
        return Math.max(0, Math.min(LAYERS - 1, (int) Math.floor(g * LAYERS)));
    }

    static void leafBlob(int L, int cx, int cy, double rad) {
        int ox = rnd.nextInt(16), oy = rnd.nextInt(16);
        int R = (int) Math.ceil(rad);
        for (int dy = -R; dy <= R; dy++) for (int dx = -R; dx <= R; dx++) {
            double d = Math.sqrt(dx * dx + dy * dy) + rnd.nextDouble() * 0.9;
            if (d > rad) continue;
            int c = leaves.getRGB(Math.floorMod(ox + dx, 16), Math.floorMod(oy + dy, 16));
            if ((c >>> 24) == 0) continue;
            put(L, cx + dx, cy + dy, c);
        }
    }

    static boolean isPink(int c) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255;
        return r > g;
    }

    static final int MIN_PIECE = 60;

    static boolean coveredUpTo(int x, int y, int k) {
        for (int i = 0; i <= k; i++) if ((layer[i].getRGB(x, y) >>> 24) != 0) return true;
        return false;
    }

    static boolean covered(int x, int y) {
        if (x < 0 || y < 0 || x >= N || y >= N) return false;
        for (BufferedImage im : layer) if ((im.getRGB(x, y) >>> 24) != 0) return true;
        return false;
    }

    static void put(int L, int x, int y, int c) {
        if (x < 0 || y < 0 || x >= N || y >= N) return;
        layer[L].setRGB(x, y, c);
        // later layers are drawn on top, so clear the pixel in later layers? no: keep the topmost wins naturally
    }

    static double smooth(double e0, double e1, double x) {
        double t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    static double[][] valueNoise(int n, int cells, Random r) {
        double[][] g = new double[cells + 1][cells + 1];
        for (double[] row : g) for (int i = 0; i < row.length; i++) row[i] = r.nextDouble();
        for (int i = 0; i <= cells; i++) { g[cells][i] = g[0][i]; g[i][cells] = g[i][0]; }
        double[][] out = new double[n][n];
        for (int x = 0; x < n; x++) for (int y = 0; y < n; y++) {
            double fx = x * (double) cells / n, fy = y * (double) cells / n;
            int ix = (int) fx, iy = (int) fy;
            double tx = fx - ix, ty = fy - iy;
            tx = tx * tx * (3 - 2 * tx); ty = ty * ty * (3 - 2 * ty);
            double a = g[ix][iy] * (1 - tx) + g[ix + 1][iy] * tx;
            double b = g[ix][iy + 1] * (1 - tx) + g[ix + 1][iy + 1] * tx;
            out[x][y] = a * (1 - ty) + b * ty;
        }
        return out;
    }
}
