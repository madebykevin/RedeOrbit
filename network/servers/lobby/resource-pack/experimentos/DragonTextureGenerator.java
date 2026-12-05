import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/** Recolors vanilla Ender Dragon UV texture into Orbit's high-contrast Glacial skin. */
public final class DragonTextureGenerator {
    private static int channel(int color, int shift) { return (color >> shift) & 255; }
    private static int mix(int a, int b, double t) { return (int)Math.round(a + (b - a) * t); }
    private static int[] sample(int luminance) {
        int[][] stops = {{0, 20, 112, 184}, {35, 24, 163, 220}, {80, 54, 207, 245}, {135, 137, 235, 255}, {195, 223, 251, 255}, {255, 255, 255, 255}};
        for (int i = 1; i < stops.length; i++) {
            if (luminance <= stops[i][0]) {
                double t = (luminance - stops[i - 1][0]) / (double)(stops[i][0] - stops[i - 1][0]);
                return new int[]{mix(stops[i - 1][1], stops[i][1], t), mix(stops[i - 1][2], stops[i][2], t), mix(stops[i - 1][3], stops[i][3], t)};
            }
        }
        return new int[]{234, 251, 255};
    }
    public static void main(String[] args) throws Exception {
        BufferedImage source = ImageIO.read(new File(args[0]));
        BufferedImage output = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < source.getHeight(); y++) for (int x = 0; x < source.getWidth(); x++) {
            int pixel = source.getRGB(x, y), alpha = channel(pixel, 24);
            if (alpha == 0) { output.setRGB(x, y, 0); continue; }
            int r = channel(pixel, 16), g = channel(pixel, 8), b = channel(pixel, 0);
            int luminance = (int)Math.round(r * .2126 + g * .7152 + b * .0722);
            int[] rgb = sample(luminance);
            output.setRGB(x, y, (alpha << 24) | (rgb[0] << 16) | (rgb[1] << 8) | rgb[2]);
        }
        ImageIO.write(output, "png", new File(args[1]));
    }
}
