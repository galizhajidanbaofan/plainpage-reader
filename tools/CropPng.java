import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 截图裁切小工具：只用来放大看某一条边上的细节。 */
public final class CropPng {
    public static void main(String[] args) throws Exception {
        File in = new File(args[0]);
        BufferedImage image = ImageIO.read(in);
        int x = Integer.parseInt(args[2]);
        int y = Integer.parseInt(args[3]);
        int w = Integer.parseInt(args[4]);
        int h = Integer.parseInt(args[5]);
        BufferedImage out = image.getSubimage(x, y, w, h);
        ImageIO.write(out, "png", new File(args[1]));
        System.out.println("cropped " + w + "x" + h + " -> " + args[1]);
    }
}
