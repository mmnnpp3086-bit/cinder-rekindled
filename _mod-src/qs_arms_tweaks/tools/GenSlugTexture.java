import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Slug Modifier icon = Iron's scattershot_modifier.png with the red shell turned blue; brass and outline stay. Args: in out [preview]. */
public class GenSlugTexture {
    public static void main(String[] a) throws Exception {
        BufferedImage in = ImageIO.read(new File(a[0]));
        int w = in.getWidth(), h = in.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int p = in.getRGB(x, y);
            float[] c = Color.RGBtoHSB(p >> 16 & 255, p >> 8 & 255, p & 255, null);
            float deg = c[0] * 360;
            boolean red = (p >>> 24) > 0 && c[1] > 0.05f && (deg < 12 || deg > 320);
            if ((p >>> 24) > 0) System.out.printf("%d,%d #%08x h=%.0f s=%.2f b=%.2f %s%n", x, y, p, deg, c[1], c[2], red ? "RED" : "");
            out.setRGB(x, y, red ? (p & 0xFF000000) | (Color.HSBtoRGB((deg > 180 ? deg - 360 : deg) / 360f + 215 / 360f, c[1], c[2]) & 0xFFFFFF) : p);
        }
        ImageIO.write(out, "png", new File(a[1]));
        if (a.length > 2) {
            int s = 16;
            BufferedImage v = new BufferedImage(w * s * 2, h * s, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < v.getHeight(); y++) for (int x = 0; x < v.getWidth(); x++) {
                int p = (x < w * s ? in : out).getRGB(x / s % w, y / s);
                v.setRGB(x, y, (p >>> 24) == 0 ? 0x8B8B8B : p);
            }
            ImageIO.write(v, "png", new File(a[2]));
        }
    }
}
