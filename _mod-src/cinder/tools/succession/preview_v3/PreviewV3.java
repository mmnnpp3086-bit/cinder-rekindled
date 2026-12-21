package local.cinder.client;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;

/**
 * Runs SuccessionStrandField + the rim exactly like SuccessionOverlay (same constants) and writes frames.
 * Compile together with SuccessionStrandField.java and SuccessionStrands.java.
 * args: strandsAtlas rimDir background outDir W H inZoneSeconds outSeconds frameEveryTicks
 */
public class PreviewV3 {
    public static void main(String[] a) throws Exception {
        BufferedImage atlas = ImageIO.read(new File(a[0]));
        BufferedImage[] rim = new BufferedImage[8];
        for (int i = 0; i < 8; i++) rim[i] = ImageIO.read(new File(a[1], "succession_rim_" + i + ".png"));
        BufferedImage bg = ImageIO.read(new File(a[2]));
        File out = new File(a[3]);
        out.mkdirs();
        int W = Integer.parseInt(a[4]), H = Integer.parseInt(a[5]);
        int inTicks = Integer.parseInt(a[6]) * 20, outTicks = Integer.parseInt(a[7]) * 20, every = Integer.parseInt(a[8]);
        SuccessionStrandField field = new SuccessionStrandField(SuccessionStrands.STRANDS.length, new Random(7));
        float progress = 0;
        int frame = 0;
        for (int t = 1; t <= inTicks + outTicks; t++) {
            boolean active = t <= inTicks;
            progress = active ? Math.min(1, progress + 1f / 200) : Math.max(0, progress - 1f / 100);
            field.tick(active);
            if (t % every != 0) continue;
            BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(bg, 0, 0, W, H, null);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            double time = t / 20.0;
            strands(g, atlas, field, 0, W, H, time);
            for (int i = 0; i < 8; i++) {
                float al = Math.max(0, Math.min(1, progress * 8 - i));
                if (al <= 0) break;
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, al * 0.8f));
                g.drawImage(rim[i], 0, 0, W, H, null);
            }
            strands(g, atlas, field, 1, W, H, time);
            g.setComposite(AlphaComposite.SrcOver);
            g.setFont(new Font("Segoe UI", Font.BOLD, Math.max(12, H / 24)));
            String label = (active ? "in zone " + (t / 20) + " s" : "left zone +" + ((t - inTicks) / 20) + " s") + " | strands " + field.alive();
            g.setColor(new Color(0, 0, 0, 160));
            g.fillRoundRect(W / 2 - 170 * H / 540, H - 60 * H / 540, 340 * H / 540, 40 * H / 540, 10, 10);
            g.setColor(Color.WHITE);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(label, W / 2 - fm.stringWidth(label) / 2, H - 32 * H / 540);
            ImageIO.write(img, "png", new File(out, String.format("f%04d.png", frame++)));
        }
    }

    static void strands(Graphics2D g, BufferedImage atlas, SuccessionStrandField field, int layer, int W, int H, double time) {
        double s = H / (double) SuccessionStrands.LAYOUT_H;
        float[][] st = SuccessionStrands.STRANDS;
        for (int i = layer; i < st.length; i += 2) {
            float al = field.alpha(i, 0);
            if (al <= 0) continue;
            float[] f = st[i];
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, al * 0.8f));
            AffineTransform base = g.getTransform();
            g.translate(f[0] * W, f[1] * H);
            g.rotate(Math.toRadians(f[2]));
            g.scale(s, s);
            double period = 7 + (i * 37 % 50) / 50.0 * 5, phase = i * 2.39;
            int len = (int) f[3];
            for (int j = 0; j * 12 < len; j++) {
                g.rotate(Math.toRadians(0.9 * Math.sin(time * 2 * Math.PI / period + phase + j * 0.7)));
                int w = Math.min(12, len - j * 12), u = (int) f[5] + j * 12, v = (int) f[6];
                g.drawImage(atlas, 0, -SuccessionStrands.MID, w, SuccessionStrands.SPRITE_H - SuccessionStrands.MID, u, v, u + w, v + SuccessionStrands.SPRITE_H, null);
                g.translate(12, 0);
            }
            g.setTransform(base);
        }
    }
}
