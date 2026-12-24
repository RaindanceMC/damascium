// Far terrain has a depth of its own, because the one of Minecraft ends too early. See docs/proof/horizon.md, 6
// BEGIN  before it is drawn: nothing gets drawn where Minecraft's terrain is
// or     after that: Minecraft gets to know how far away it is
uniform sampler2D Depth;
uniform vec2 Change; // from the depth of far terrain to the other one

void main() {
	float depth = texelFetch(Depth, ivec2(gl_FragCoord.xy), 0).r;
#ifdef BEGIN
	gl_FragDepth = depth < 1.0 ? 0.0 : 1.0;
#else
	if (depth == 0.0 || depth == 1.0) {
		discard;
	}
	// What is too far away for it still lies in front of the sky
	gl_FragDepth = min((depth * 2.0 - 1.0) * Change.x + Change.y, 0.9999999);
#endif
}
