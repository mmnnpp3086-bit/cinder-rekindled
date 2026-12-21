import javax.imageio.ImageIO; import java.awt.*; import java.awt.image.BufferedImage; import java.io.File;
/** args: layersDir background out progress [width height]  - renders like the in-game layer (stretched, alpha per layer). */
public class Preview { public static void main(String[] a) throws Exception {
  int W = a.length > 4 ? Integer.parseInt(a[4]) : 1280, H = a.length > 5 ? Integer.parseInt(a[5]) : 720; double p = Double.parseDouble(a[3]);
  BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB); Graphics2D g = out.createGraphics();
  g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
  g.drawImage(ImageIO.read(new File(a[1])), 0, 0, W, H, null);
  g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
  int L = 8; for (int i = 0; i < L; i++) { float al = (float) Math.max(0, Math.min(1, p * L - i)); if (al <= 0) continue;
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, al)); g.drawImage(ImageIO.read(new File(a[0], "succession_rim_" + i + ".png")), 0, 0, W, H, null); }
  ImageIO.write(out, "png", new File(a[2])); } }
