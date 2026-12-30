#ifndef BTC_SETTINGS
#define BTC_SETTINGS

#define LOOK 0 // [0 1]
#define EXPOSURE 0.0 // [-2.0 -1.5 -1.0 -0.5 0.0 0.5 1.0 1.5 2.0]

#define SHADOW_FILTER 1 // [0 1 2 3]
const int shadowMapResolution = 2048; // [1024 1536 2048 3072 4096]
const float shadowDistance = 128.0; // [64.0 96.0 128.0 160.0 192.0 256.0]

#define WATER_REFLECTIONS 1 // [0 1 2 3]
#define WATER_WAVES 2 // [0 1 2 3]

#define LIGHT_SHAFTS 2 // [0 1 2 3 4]
#define SHAFT_STRENGTH 1.0 // [0.25 0.5 0.75 1.0 1.25 1.5 2.0]

#define SKY_QUALITY 1 // [0 1 2]

#define BLOOM_QUALITY 2 // [1 2 3]
#define BLOOM_STRENGTH 1.0 // [0.0 0.25 0.5 0.75 1.0 1.25 1.5 2.0]

#ifdef WORLD_EARTH
const float sunPathRotation = -25.0; // [-40.0 -35.0 -30.0 -25.0 -20.0 -15.0 -10.0 -5.0 0.0 5.0 10.0 15.0 20.0 25.0 30.0 35.0 40.0]
#endif

#endif
