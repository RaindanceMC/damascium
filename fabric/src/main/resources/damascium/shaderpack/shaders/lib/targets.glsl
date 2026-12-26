// What is in the buffers. Only one file declares them, so all programs agree
/*
const int colortex0Format = RGBA8;            // color of the surface, ambient occlusion
const int colortex1Format = RGBA16;           // light of blocks and of the sky, normal, material, nothing
const int colortex2Format = R11F_G11F_B10F;   // the picture as light
const int colortex3Format = R11F_G11F_B10F;   // the last picture
const int colortex4Format = RGBA16F;          // clouds, and how much shines through
const int colortex5Format = RGBA16F;          // light in the air, and how much shines through
const int colortex6Format = R11F_G11F_B10F;   // the picture without water, for what water shows
const int colortex7Format = RGBA16F;   // the sky, see sky.glsl
const int colortex8Format = RG16F;            // how far away everything but water is, and how open its corners are
const int colortex9Format = R11F_G11F_B10F;   // northern lights and the sky of the End, see night.glsl
const int colortex10Format = R11F_G11F_B10F;  // the picture with a quarter of its width and height
const int colortex11Format = R11F_G11F_B10F;  // what glows around bright things
*/
// As bright as the sky, for whatever is see-through in front of it
const vec4 colortex0ClearColor = vec4(0.6, 0.7019608, 0.8, 1.0);
const bool colortex1Clear = false;
const bool colortex2Clear = false;
const bool colortex3Clear = false;
const bool colortex4Clear = false;
const bool colortex5Clear = false;
const bool colortex6Clear = false;
const bool colortex7Clear = false;
const bool colortex8Clear = false;
const bool colortex9Clear = false;
const bool colortex10Clear = false;
const bool colortex11Clear = false;
