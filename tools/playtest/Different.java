import java.io.File;
import javax.imageio.ImageIO;

/** How many pixels of two pictures differ by more than rounding. */
class Different {
	private static final int ROUNDING = 2;

	public static void main(String[] files) throws Exception {
		var one = ImageIO.read(new File(files[0]));
		var other = ImageIO.read(new File(files[1]));
		int different = 0;
		for (int y = 0; y < one.getHeight(); y++) {
			for (int x = 0; x < one.getWidth(); x++) {
				int a = one.getRGB(x, y), b = other.getRGB(x, y);
				boolean same = true;
				for (int shift = 0; shift < 24; shift += 8) {
					same &= Math.abs((a >> shift & 0xFF) - (b >> shift & 0xFF)) <= ROUNDING;
				}
				different += same ? 0 : 1;
			}
		}
		System.out.println(different);
	}
}
