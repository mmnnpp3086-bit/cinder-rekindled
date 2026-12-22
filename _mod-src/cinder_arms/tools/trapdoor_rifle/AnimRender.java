import com.google.gson.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.imageio.*;
import javax.imageio.metadata.*;

/**
 * First person preview of a gun animation (vanilla hand position, Iron's display transform, player arms), approximation only.
 * -DhandZ=4 for pistols (pistol_display), default 2 for rifles (gun_display).
 * -Dshow=bone:from-to+from-to,... draws a bone only in that time window (or "bone:-" never); -Dskip=at,to jumps like TopLoadConfig (gif).
 * Usage: AnimRender geo.json texture.png file.animation.json animation out.png|out.gif width [times comma separated | fps]
 */
public class AnimRender {
    static double ease(String e, double t) {
        return switch (e) { case "easeInOutSine" -> (1-Math.cos(Math.PI*t))/2; case "easeInSine" -> 1-Math.cos(Math.PI*t/2);
            case "easeOutSine" -> Math.sin(Math.PI*t/2); case "easeInQuad" -> t*t; default -> t; };
    }
    static double[] val(JsonElement k) {
        JsonArray v = k.isJsonArray() ? k.getAsJsonArray() : k.getAsJsonObject().getAsJsonArray("vector");
        return new double[]{v.get(0).getAsDouble(), v.get(1).getAsDouble(), v.get(2).getAsDouble()};
    }
    static double[] sample(JsonObject bone, String ch, double t) {
        if (bone == null || !bone.has(ch)) return new double[3];
        JsonObject c = bone.getAsJsonObject(ch);
        if (c.has("vector")) return val(c);
        double pt = -1; double[] pv = null;
        for (var en : c.entrySet()) {
            double kt = Double.parseDouble(en.getKey()); double[] v = val(en.getValue());
            if (kt >= t) {
                if (pv == null) return v;
                JsonObject o = en.getValue().getAsJsonObject();
                double f = ease(o.has("easing") ? o.get("easing").getAsString() : "linear", kt == pt ? 1 : (t-pt)/(kt-pt));
                for (int i = 0; i < 3; i++) v[i] = pv[i] + (v[i]-pv[i])*f;
                return v;
            }
            pt = kt; pv = v;
        }
        return pv;
    }
    static JsonObject visible(JsonObject geo, double t) {
        String show = System.getProperty("show"); if (show == null) return geo;
        geo = geo.deepCopy();
        for (String s : show.split(",")) {
            String[] p = s.split(":"); boolean on = false;
            for (String r : p[1].split("\\+")) { String[] w = r.split("-"); on |= w.length == 2 && t >= Double.parseDouble(w[0]) && t < Double.parseDouble(w[1]); }
            if (on) continue;
            for (JsonElement b : geo.getAsJsonArray("bones")) if (b.getAsJsonObject().get("name").getAsString().equals(p[0])) b.getAsJsonObject().remove("cubes");
        }
        return geo;
    }
    static BufferedImage frame(JsonObject geo, BufferedImage tex, double tw, JsonObject anim, JsonObject idle, double t, int W, int H) {
        geo = visible(geo, t);
        JsonObject bones = anim.getAsJsonObject("bones"), ib = idle.getAsJsonObject("bones");
        Map<String,double[]> rot = new HashMap<>(), pos = new HashMap<>();
        for (JsonElement b : geo.getAsJsonArray("bones")) {
            String n = b.getAsJsonObject().get("name").getAsString();
            for (String ch : new String[]{"rotation","position"}) {
                JsonObject src = bones.has(n) && bones.getAsJsonObject(n).has(ch) ? bones.getAsJsonObject(n) : ib.has(n) ? ib.getAsJsonObject(n) : null;
                (ch.equals("rotation") ? rot : pos).put(n, sample(src, ch, t));
            }
        }
        double k = 1/16.0;
        double[] view = GeoRender.mul(GeoRender.tr(0.56-k, -0.52+0.01, -0.72-Double.parseDouble(System.getProperty("handZ", "2"))*k), GeoRender.mul(GeoRender.rz(Math.toRadians(8)), new double[]{k,0,0,0,0,k,0,0,0,0,k,0,0,0,0,1}));
        Map<String,double[]> mats = new HashMap<>();
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics(); g.setColor(new Color(0x8a929c)); g.fillRect(0,0,W,H);
        double[] zb = new double[W*H];
        for (GeoRender.Quad q : GeoRender.quads(geo, rot, pos, mats)) draw(img, zb, view, q, tex, tex.getWidth()/tw);
        BufferedImage skin = new BufferedImage(4, 1, BufferedImage.TYPE_INT_ARGB);
        int[] sc = {0xffc89a7a, 0xffb5886a, 0xff3f6fa8, 0xff345d8e}; for (int i=0;i<4;i++) skin.setRGB(i,0,sc[i]);
        for (String arm : new String[]{"right_arm","left_arm"}) {
            double[] m = mats.get(arm);
            box(img, zb, view, m, skin, 0, 4.5, 0); box(img, zb, view, m, skin, 4.5, 12, 2);
        }
        g.setColor(Color.WHITE); g.setFont(new Font("SansSerif", Font.BOLD, 14)); g.drawString(String.format(Locale.ROOT, "%.2f s", t), 8, 18);
        return img;
    }
    /** arm slice: bone origin = finger tips, +y = towards the shoulder */
    static void box(BufferedImage img, double[] zb, double[] view, double[] m, BufferedImage skin, double y0, double y1, int c) {
        double a=-2, b=2; double[][][] f = {
            {{a,y0,a},{b,y0,a},{b,y1,a},{a,y1,a}}, {{a,y0,b},{b,y0,b},{b,y1,b},{a,y1,b}}, {{a,y0,a},{a,y0,b},{a,y1,b},{a,y1,a}},
            {{b,y0,a},{b,y0,b},{b,y1,b},{b,y1,a}}, {{a,y0,a},{b,y0,a},{b,y0,b},{a,y0,b}}, {{a,y1,a},{b,y1,a},{b,y1,b},{a,y1,b}}};
        for (int i=0;i<6;i++) {
            double[][] w = new double[4][]; for (int j=0;j<4;j++) w[j] = GeoRender.ap(m, f[i][j]);
            double u = c + (i==2||i==3 ? 1 : 0) + 0.5;
            draw(img, zb, view, new GeoRender.Quad(w, new double[][]{{u,.5},{u,.5},{u,.5},{u,.5}}), skin, 1);
        }
    }
    static void draw(BufferedImage img, double[] zb, double[] view, GeoRender.Quad q, BufferedImage tex, double k) {
        double near = 0.05, f = img.getHeight()/2.0/Math.tan(Math.toRadians(35));
        List<double[]> in = new ArrayList<>(), out = new ArrayList<>();
        for (int i=0;i<4;i++) { double[] v = GeoRender.ap(view, q.p()[i]); in.add(new double[]{v[0],v[1],-v[2],q.uv()[i][0],q.uv()[i][1]}); }
        double[] p=in.get(0), a=in.get(1), b=in.get(3);
        double nx=(a[1]-p[1])*(b[2]-p[2])-(a[2]-p[2])*(b[1]-p[1]), ny=(a[2]-p[2])*(b[0]-p[0])-(a[0]-p[0])*(b[2]-p[2]), nz=(a[0]-p[0])*(b[1]-p[1])-(a[1]-p[1])*(b[0]-p[0]);
        double l=Math.sqrt(nx*nx+ny*ny+nz*nz); if (l<1e-12) return;
        double light = 0.82 + 0.18*Math.abs(ny/l);
        for (int i=0;i<4;i++) {
            double[] c=in.get(i), d=in.get((i+1)%4);
            if (c[2]>=near) out.add(c);
            if ((c[2]>=near)!=(d[2]>=near)) { double s=(near-c[2])/(d[2]-c[2]); double[] n=new double[5]; for(int j=0;j<5;j++) n[j]=c[j]+(d[j]-c[j])*s; out.add(n); }
        }
        int W=img.getWidth(), H=img.getHeight();
        for (int i=1;i+1<out.size();i++) {
            double[][] t={out.get(0),out.get(i),out.get(i+1)}; double[] x=new double[3], y=new double[3], w=new double[3];
            for (int j=0;j<3;j++) { w[j]=1/t[j][2]; x[j]=W/2.0+t[j][0]*w[j]*f; y[j]=H/2.0-t[j][1]*w[j]*f; }
            double det=(x[1]-x[0])*(y[2]-y[0])-(x[2]-x[0])*(y[1]-y[0]); if (Math.abs(det)<1e-9) continue;
            int xa=(int)Math.max(0,Math.min(x[0],Math.min(x[1],x[2]))), xb=(int)Math.min(W-1,Math.max(x[0],Math.max(x[1],x[2])));
            int ya=(int)Math.max(0,Math.min(y[0],Math.min(y[1],y[2]))), yb=(int)Math.min(H-1,Math.max(y[0],Math.max(y[1],y[2])));
            for (int py=ya;py<=yb;py++) for (int px=xa;px<=xb;px++) {
                double dx=px+.5-x[0], dy=py+.5-y[0], s=(dx*(y[2]-y[0])-(x[2]-x[0])*dy)/det, r=((x[1]-x[0])*dy-dx*(y[1]-y[0]))/det;
                if (s<0||r<0||s+r>1) continue;
                double iz=w[0]*(1-s-r)+w[1]*s+w[2]*r; if (iz<=zb[py*W+px]) continue;
                double u=(t[0][3]*w[0]*(1-s-r)+t[1][3]*w[1]*s+t[2][3]*w[2]*r)/iz, v=(t[0][4]*w[0]*(1-s-r)+t[1][4]*w[1]*s+t[2][4]*w[2]*r)/iz;
                int tx=(int)Math.floor(u*k), ty=(int)Math.floor(v*k); if (tx<0||ty<0||tx>=tex.getWidth()||ty>=tex.getHeight()) continue;
                int c=tex.getRGB(tx,ty); if ((c>>>24)<26) continue;
                zb[py*W+px]=iz;
                img.setRGB(px,py,(int)(((c>>16)&255)*light)<<16|(int)(((c>>8)&255)*light)<<8|(int)((c&255)*light));
            }
        }
    }
    public static void main(String[] a) throws Exception {
        JsonObject g = JsonParser.parseString(Files.readString(Path.of(a[0]))).getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        BufferedImage tex = ImageIO.read(new File(a[1]));
        double tw = g.getAsJsonObject("description").get("texture_width").getAsDouble();
        JsonObject an = JsonParser.parseString(Files.readString(Path.of(a[2]))).getAsJsonObject().getAsJsonObject("animations");
        JsonObject anim = an.getAsJsonObject(a[3]), idle = an.getAsJsonObject("idle");
        int W = Integer.parseInt(a[5]), H = W*9/16;
        if (a[4].endsWith(".gif")) {
            double fps = Double.parseDouble(a[6]), len = anim.get("animation_length").getAsDouble();
            ImageWriter w = ImageIO.getImageWritersByFormatName("gif").next();
            try (var os = ImageIO.createImageOutputStream(Files.newOutputStream(Path.of(a[4])))) {
                w.setOutput(os); w.prepareWriteSequence(null);
                String[] sk = System.getProperty("skip", "0,0").split(","); double at = Double.parseDouble(sk[0]), jump = Double.parseDouble(sk[1])-at;
                int n = (int)Math.round((len-jump)*fps);
                for (int i=0;i<=n;i++) {
                    BufferedImage f = frame(g, tex, tw, anim, idle, i/fps >= at ? i/fps+jump : i/fps, W, H);
                    IIOMetadata md = w.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(f), null);
                    IIOMetadataNode r = (IIOMetadataNode) md.getAsTree(md.getNativeMetadataFormatName());
                    IIOMetadataNode gce = (IIOMetadataNode) r.getElementsByTagName("GraphicControlExtension").item(0);
                    gce.setAttribute("delayTime", Integer.toString(i==n ? 80 : (int)Math.round(100/fps)));
                    if (i==0) { IIOMetadataNode ex = new IIOMetadataNode("ApplicationExtensions"), e = new IIOMetadataNode("ApplicationExtension");
                        e.setAttribute("applicationID","NETSCAPE"); e.setAttribute("authenticationCode","2.0"); e.setUserObject(new byte[]{1,0,0}); ex.appendChild(e); r.appendChild(ex); }
                    md.setFromTree(md.getNativeMetadataFormatName(), r);
                    w.writeToSequence(new IIOImage(f, null, md), null);
                }
                w.endWriteSequence();
            }
        } else {
            String[] ts = a[6].split(","); int cols = 3, rows = (ts.length+2)/3;
            BufferedImage o = new BufferedImage(W*cols, H*rows, 1); Graphics2D gr = o.createGraphics();
            for (int i=0;i<ts.length;i++) gr.drawImage(frame(g, tex, tw, anim, idle, Double.parseDouble(ts[i]), W, H), (i%cols)*W, (i/cols)*H, null);
            ImageIO.write(o, "png", new File(a[4]));
        }
    }
}
