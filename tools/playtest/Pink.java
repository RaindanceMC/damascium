import java.io.File;
import javax.imageio.ImageIO;

/** How many percent of a picture have the colour that the terrain gets from the shader pack in this folder. */
class Pink {
	public static void main(String[] files) throws Exception {
		var picture = ImageIO.read(new File(files[0]));
		int pink = 0;
		for (int y = 0; y < picture.getHeight(); y++) {
			for (int x = 0; x < picture.getWidth(); x++) {
				pink += (picture.getRGB(x, y) & 0xFFFFFF) == 0xFF00FF ? 1 : 0;
			}
		}
		System.out.println(100 * pink / (picture.getWidth() * picture.getHeight()));
	}
}
