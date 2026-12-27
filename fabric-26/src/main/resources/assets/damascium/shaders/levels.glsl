// The levels of the pyramid lie one behind the other, each a quarter as large as the one before. Its sides can be halved that often
int placeOf(ivec2 size, ivec2 at, int level) {
	ivec2 here = size >> level;
	return (size.x * size.y - here.x * here.y) / 3 * 4 + at.y * here.x + at.x;
}
