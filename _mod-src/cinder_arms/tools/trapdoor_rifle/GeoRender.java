import com.google.gson.*;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Small offline renderer for GeckoLib guns (same cube baking and box UV as GeckoLib 4.9.4), only for previews.
 * Usage: GeoRender geo.json texture.png out.png yaw pitch pixelsPerUnit [bone:rx,ry,rz ...] [crop:zMin,zMax]
 * yaw 90 = right side of the gun, -90 = left side.
 */
public class GeoRender {
    static double[] mul(double[] a, double[] b) {
        double[] r = new double[16];
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) for (int k = 0; k < 4; k++) r[i*4+j] += a[i*4+k]*b[k*4+j];
        return r;
    }
    static double[] tr(double x, double y, double z) { return new double[]{1,0,0,x, 0,1,0,y, 0,0,1,z, 0,0,0,1}; }
    static double[] rx(double a) { double c=Math.cos(a), s=Math.sin(a); return new double[]{1,0,0,0, 0,c,-s,0, 0,s,c,0, 0,0,0,1}; }
    static double[] ry(double a) { double c=Math.cos(a), s=Math.sin(a); return new double[]{c,0,s,0, 0,1,0,0, -s,0,c,0, 0,0,0,1}; }
    static double[] rz(double a) { double c=Math.cos(a), s=Math.sin(a); return new double[]{c,-s,0,0, s,c,0,0, 0,0,1,0, 0,0,0,1}; }
    static double[] rot(double[] p, double[] r) {
        double[] m = tr(-p[0], p[1], p[2]);
        m = mul(m, rz(Math.toRadians(r[2]))); m = mul(m, ry(-Math.toRadians(r[1]))); m = mul(m, rx(-Math.toRadians(r[0])));
        return mul(m, tr(p[0], -p[1], -p[2]));
    }
    static double[] ap(double[] m, double[] v) {
        return new double[]{m[0]*v[0]+m[1]*v[1]+m[2]*v[2]+m[3], m[4]*v[0]+m[5]*v[1]+m[6]*v[2]+m[7], m[8]*v[0]+m[9]*v[1]+m[10]*v[2]+m[11]};
    }
    static double[] vec(JsonObject o, String k) {
        double[] r = new double[3];
        if (o.has(k)) for (int i = 0; i < 3; i++) r[i] = o.getAsJsonArray(k).get(i).getAsDouble();
        return r;
    }
    record Quad(double[][] p, double[][] uv) {}

    public static List<Quad> quads(JsonObject geo, Map<String, double[]> pose) { return quads(geo, pose, Map.of(), new HashMap<>()); }
    public static List<Quad> quads(JsonObject geo, Map<String, double[]> pose, Map<String, double[]> move, Map<String, double[]> mats) {
        List<Quad> out = new ArrayList<>();
        for (JsonElement be : geo.getAsJsonArray("bones")) {
            JsonObject b = be.getAsJsonObject();
            double[] r = vec(b, "rotation"), extra = pose.get(b.get("name").getAsString());
            if (extra != null) for (int i = 0; i < 3; i++) r[i] += extra[i];
            double[] m = rot(vec(b, "pivot"), r);
            double[] mv = move.get(b.get("name").getAsString());
            if (mv != null) m = mul(tr(-mv[0], mv[1], mv[2]), m);
            if (b.has("parent")) m = mul(mats.get(b.get("parent").getAsString()), m);
            mats.put(b.get("name").getAsString(), m);
            if (!b.has("cubes")) continue;
            for (JsonElement ce : b.getAsJsonArray("cubes")) {
                JsonObject c = ce.getAsJsonObject();
                double[] o = vec(c, "origin"), s = vec(c, "size");
                double f = c.has("inflate") ? c.get("inflate").getAsDouble() : 0;
                double[] cm = mul(m, rot(vec(c, "pivot"), vec(c, "rotation")));
                double x0 = -(o[0]+s[0])-f, x1 = -o[0]+f, y0 = o[1]-f, y1 = o[1]+s[1]+f, z0 = o[2]-f, z1 = o[2]+s[2]+f;
                if (c.get("uv").isJsonObject()) { // UV per face, faces that are missing are not drawn
                    JsonObject fs = c.getAsJsonObject("uv");
                    double[][][] ps = {{{x0,y1,z1},{x0,y1,z0},{x0,y0,z0},{x0,y0,z1}}, {{x1,y1,z0},{x1,y1,z1},{x1,y0,z1},{x1,y0,z0}}, {{x0,y1,z0},{x1,y1,z0},{x1,y0,z0},{x0,y0,z0}},
                        {{x1,y1,z1},{x0,y1,z1},{x0,y0,z1},{x1,y0,z1}}, {{x0,y1,z1},{x1,y1,z1},{x1,y1,z0},{x0,y1,z0}}, {{x0,y0,z0},{x1,y0,z0},{x1,y0,z1},{x0,y0,z1}}};
                    String[] ns = {"west", "east", "north", "south", "up", "down"};
                    for (int i = 0; i < 6; i++) if (fs.has(ns[i])) {
                        JsonArray p = fs.getAsJsonObject(ns[i]).getAsJsonArray("uv"), q = fs.getAsJsonObject(ns[i]).getAsJsonArray("uv_size");
                        add(out, cm, p.get(0).getAsDouble(), p.get(1).getAsDouble(), q.get(0).getAsDouble(), q.get(1).getAsDouble(), ps[i]);
                    }
                    continue;
                }
                double u = c.getAsJsonArray("uv").get(0).getAsDouble(), v = c.getAsJsonArray("uv").get(1).getAsDouble();
                double sx = Math.floor(s[0]), sy = Math.floor(s[1]), sz = Math.floor(s[2]);
                add(out, cm, u+sz+sx, v+sz, sz, sy, new double[][]{{x0,y1,z1},{x0,y1,z0},{x0,y0,z0},{x0,y0,z1}}); // west
                add(out, cm, u, v+sz, sz, sy, new double[][]{{x1,y1,z0},{x1,y1,z1},{x1,y0,z1},{x1,y0,z0}});         // east
                add(out, cm, u+sz, v+sz, sx, sy, new double[][]{{x0,y1,z0},{x1,y1,z0},{x1,y0,z0},{x0,y0,z0}});      // north
                add(out, cm, u+sz+sx+sz, v+sz, sx, sy, new double[][]{{x1,y1,z1},{x0,y1,z1},{x0,y0,z1},{x1,y0,z1}});// south
                add(out, cm, u+sz, v, sx, sz, new double[][]{{x0,y1,z1},{x1,y1,z1},{x1,y1,z0},{x0,y1,z0}});         // up
                add(out, cm, u+sz+sx, v+sz, sx, -sz, new double[][]{{x0,y0,z0},{x1,y0,z0},{x1,y0,z1},{x0,y0,z1}});  // down
            }
        }
        return out;
    }
    static void add(List<Quad> out, double[] m, double u, double v, double us, double vs, double[][] p) {
        if (us == 0 || vs == 0) return;
        double[][] w = new double[4][];
        for (int i = 0; i < 4; i++) w[i] = ap(m, p[i]);
        out.add(new Quad(w, new double[][]{{u+us, v}, {u, v}, {u, v+vs}, {u+us, v+vs}}));
    }

    public static BufferedImage render(List<Quad> qs, BufferedImage tex, int texW, int texH, double yaw, double pitch, double ppu, double[] crop, int bg) {
        double[] view = mul(rx(Math.toRadians(pitch)), ry(Math.toRadians(-yaw)));
        double minX=1e9, minY=1e9, maxX=-1e9, maxY=-1e9;
        List<double[][]> pts = new ArrayList<>();
        for (Quad q : qs) {
            double[][] w = new double[4][];
            for (int i = 0; i < 4; i++) {
                w[i] = ap(view, q.p[i]);
                if (crop != null && (q.p[i][2] < crop[0] || q.p[i][2] > crop[1])) continue;
                minX=Math.min(minX,w[i][0]); maxX=Math.max(maxX,w[i][0]); minY=Math.min(minY,w[i][1]); maxY=Math.max(maxY,w[i][1]);
            }
            pts.add(w);
        }
        int W = (int)((maxX-minX+2)*ppu), H = (int)((maxY-minY+2)*ppu);
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        for (int y=0;y<H;y++) for (int x=0;x<W;x++) img.setRGB(x,y,bg);
        double[] zb = new double[W*H]; Arrays.fill(zb, -1e9);
        double k = tex.getWidth()/(double)texW;
        for (int n=0;n<qs.size();n++) {
            double[][] w = pts.get(n), uv = qs.get(n).uv, wp = qs.get(n).p;
            double[] e1={wp[1][0]-wp[0][0],wp[1][1]-wp[0][1],wp[1][2]-wp[0][2]}, e2={wp[3][0]-wp[0][0],wp[3][1]-wp[0][1],wp[3][2]-wp[0][2]};
            double[] nn={e1[1]*e2[2]-e1[2]*e2[1], e1[2]*e2[0]-e1[0]*e2[2], e1[0]*e2[1]-e1[1]*e2[0]};
            double l=Math.sqrt(nn[0]*nn[0]+nn[1]*nn[1]+nn[2]*nn[2]); if (l<1e-9) continue;
            double up=Math.abs(nn[1]/l)*(nn[1]>0?1:-1), side=Math.abs(nn[0]/l);
            double light = 0.80 + 0.08*side + 0.20*Math.max(up,Math.max(0,-up)*0.0) - 0.0;
            double ax=(w[1][0]-w[0][0])*ppu, ay=-(w[1][1]-w[0][1])*ppu, bx=(w[3][0]-w[0][0])*ppu, by=-(w[3][1]-w[0][1])*ppu;
            double det=ax*by-ay*bx; if (Math.abs(det)<1e-6) continue;
            double ox=(w[0][0]-minX+1)*ppu, oy=(maxY-w[0][1]+1)*ppu;
            int xa=(int)Math.floor(Math.min(ox,Math.min(ox+ax,Math.min(ox+bx,ox+ax+bx)))), xb=(int)Math.ceil(Math.max(ox,Math.max(ox+ax,Math.max(ox+bx,ox+ax+bx))));
            int ya=(int)Math.floor(Math.min(oy,Math.min(oy+ay,Math.min(oy+by,oy+ay+by)))), yb=(int)Math.ceil(Math.max(oy,Math.max(oy+ay,Math.max(oy+by,oy+ay+by))));
            for (int y=Math.max(0,ya);y<Math.min(H,yb);y++) for (int x=Math.max(0,xa);x<Math.min(W,xb);x++) {
                double px=x+0.5-ox, py=y+0.5-oy, a=(px*by-py*bx)/det, b=(ax*py-ay*px)/det;
                if (a<0||b<0||a>=1||b>=1) continue;
                double z=w[0][2]+a*(w[1][2]-w[0][2])+b*(w[3][2]-w[0][2]);
                if (z<=zb[y*W+x]) continue;
                double u=uv[0][0]+a*(uv[1][0]-uv[0][0]), v=uv[0][1]+b*(uv[3][1]-uv[0][1]);
                int tx=(int)Math.floor(u*k), ty=(int)Math.floor(v*k);
                if (tx<0||ty<0||tx>=tex.getWidth()||ty>=tex.getHeight()) continue;
                int c=tex.getRGB(tx,ty); if ((c>>>24)<26) continue;
                zb[y*W+x]=z;
                int r=(int)Math.min(255,((c>>16)&255)*light), g=(int)Math.min(255,((c>>8)&255)*light), bl=(int)Math.min(255,(c&255)*light);
                img.setRGB(x,y,0xff000000|r<<16|g<<8|bl);
            }
        }
        return img;
    }

    public static void main(String[] a) throws Exception {
        JsonObject g = JsonParser.parseString(Files.readString(Path.of(a[0]))).getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        JsonObject d = g.getAsJsonObject("description");
        Map<String,double[]> pose = new HashMap<>(); double[] crop = null;
        for (int i=6;i<a.length;i++) {
            String[] p = a[i].split(":"), n = p[1].split(",");
            double[] v = new double[n.length]; for (int j=0;j<n.length;j++) v[j]=Double.parseDouble(n[j]);
            if (p[0].equals("crop")) crop = v; else pose.put(p[0], v);
        }
        BufferedImage img = render(quads(g, pose), ImageIO.read(new File(a[1])), d.get("texture_width").getAsInt(), d.get("texture_height").getAsInt(),
                Double.parseDouble(a[3]), Double.parseDouble(a[4]), Double.parseDouble(a[5]), crop, 0xff8a929c);
        ImageIO.write(img, "png", new File(a[2]));
    }
}
