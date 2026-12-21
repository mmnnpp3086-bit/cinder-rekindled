import javax.imageio.ImageIO; import java.awt.*; import java.awt.geom.AffineTransform; import java.awt.image.BufferedImage; import java.io.File; import java.nio.file.*; import java.util.*; import java.util.regex.*;
/** Renders the strand overlay like SuccessionOverlay does. args: atlas.png SuccessionStrands.java background out progress timeSeconds [W H] */
public class PreviewStrands { public static void main(String[] a) throws Exception {
  BufferedImage atlas = ImageIO.read(new File(a[0])); java.util.List<float[]> st = new ArrayList<>();
  Matcher m = Pattern.compile("\\{([-0-9.f, ]+)\\},").matcher(Files.readString(Path.of(a[1])));
  while (m.find()) { String[] p = m.group(1).split(","); float[] f = new float[p.length]; for (int i = 0; i < p.length; i++) f[i] = Float.parseFloat(p[i].trim().replace("f", "")); st.add(f); }
  double prog = Double.parseDouble(a[4]), time = Double.parseDouble(a[5]);
  int W = a.length > 6 ? Integer.parseInt(a[6]) : 1280, H = a.length > 7 ? Integer.parseInt(a[7]) : 720;
  BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB); Graphics2D g = out.createGraphics();
  g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
  g.drawImage(ImageIO.read(new File(a[2])), 0, 0, W, H, null);
  g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
  g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.8f));
  double s = H / 256.0; int SEG = 12, MID = 14, SH = 28; double GROW = 0.6, AMP = 0.9;
  for (int i = 0; i < st.size(); i++) { float[] f = st.get(i);
    double reveal = Math.max(0, Math.min(1, (prog - f[4]) / GROW)); if (reveal <= 0) continue; int vis = (int) Math.ceil(reveal * f[3]);
    AffineTransform base = g.getTransform(); g.translate(f[0] * W, f[1] * H); g.rotate(Math.toRadians(f[2])); g.scale(s, s);
    double period = 7 + (i * 37 % 50) / 10.0, phase = i * 2.39;
    for (int j = 0; j * SEG < vis; j++) { g.rotate(Math.toRadians(AMP * Math.sin(time * 2 * Math.PI / period + phase + j * 0.7)));
      int w = Math.min(SEG, vis - j * SEG); int u = (int) f[5] + j * SEG, v = (int) f[6];
      g.drawImage(atlas, 0, -MID, w, SH - MID, u, v, u + w, v + SH, null); g.translate(SEG, 0); }
    g.setTransform(base); }
  ImageIO.write(out, "png", new File(a[5].equals("x") ? a[3] : a[3])); } }
