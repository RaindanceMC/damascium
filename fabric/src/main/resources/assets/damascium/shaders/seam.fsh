// Far terrain has a depth of its own, because the one of Minecraft ends too early. See docs/proof/horizon.md, 6 and 10
// BEGIN  before it is drawn: nothing gets drawn where Minecraft's terrain is
// JOIN   after a shader pack has drawn it: the same, but everywhere else as Minecraft would have it
// or     after that: Minecraft gets to know how far away it is
uniform sampler2D Depth;
uniform vec2 Change; // from the depth of far terrain to the other one
#ifdef JOIN
uniform sampler2D Nearby;
#endif

void main() {
	float depth = texelFetch(Depth, ivec2(gl_FragCoord.xy), 0).r;
#ifdef BEGIN
	gl_FragDepth = depth < 1.0 ? 0.0 : 1.0;
#else
	// What is too far away for it still lies in front of the sky
	float changed = min((depth * 2.0 - 1.0) * Change.x + Change.y, 0.9999999);
#ifdef JOIN
	gl_FragDepth = texelFetch(Nearby, ivec2(gl_FragCoord.xy), 0).r < 1.0 ? 0.0 : depth == 1.0 ? 1.0 : changed;
#else
	if (depth == 0.0 || depth == 1.0) {
		discard;
	}
	gl_FragDepth = changed;
#endif
#endif
}
