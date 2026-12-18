/** The first part of the game (the prologue 7 and its maps, the Crash room 1, the Rabbit hole 51-55, the Library of
 * Dreams 101, Lutwidge 2 with the fog park 6, the asylum 12/66–69 with Edith, side rooms and the witch’s house, upper Lutwidge 8/151, the Library ascent 48/171/172/175; the forest 44/161 with Ganover station
 * 45/163/164): `voxelize-map.mjs start`, for a video card the whole game's atlas is too big for. */
export const START_MAPS = [7, 110, 97, 98, 99, 185, 121, 190, 191, 192, 188, 189, 195, 186, 187, 388, 390, 389, 391, 1, 51, 52, 54,
  136, 53, 55, 132, 101, 152, 198, 215, 100, 181, 2, 5, 166, 56, 131, 4, 3, 59, 58, 130, 6, 12, 66, 67, 68, 69, 22, 85, 20, 21, 70, 50, 176, 8, 151, 48, 171, 172, 175, 44, 45, 161, 163, 164];

/** Wider exploration preset. Includes both branches of the forest maze and both beach states. */
export const WORLD_MAPS = [
  ...START_MAPS,
  // Upper Lutwidge through Oxward and the Clock Tower
  153, 9, 150, 17, 155, 154, 149, 156, 24, 157, 158, 159, 160, 43,
  // Smoking Forest and the lift to Billingsgate
  47, 126, 182, 311, 127, 133, 128, 129,
  // Market and slaughterhouse
  25, 86, 91, 92, 30, 95, 102, 96, 103, 106, 105,
  // Carroll River and the lift back to Oxward
  31, 107, 23, 32, 111, 146, 108, 109, 180, 261,
  // Pier, beach and first stretch of the sea
  93, 94, 26, 201, 27, 113, 28,
  // Liddell Cemetery, castle entrance and pond
  33, 184, 34, 61, 62, 35, 104, 36, 37, 63, 16, 65, 64,
  // Spore Forest, village and the Duchess's gate
  38, 71, 72, 73, 18, 41, 39, 40, 87, 88, 89, 90, 74,
  // Beyond Ganover, with the passage to the Library through the Chaos Dungeon
  162, 46, 57, 177, 165, 202,
  // Red Castle, from croquet to the throne and court
  134, 135, 142, 148, 143, 144, 145, 138, 137, 147, 183,
  // Duchess's mansion and the way through its cellar to the Pumpkin House
  75, 76, 77, 200, 19, 78, 79, 80, 81, 82, 42, 83, 84, 115, 116,
  // Oyster Sea, ship graveyard, Atlantic and the depths
  252, 117, 118, 119, 120, 122, 123, 124, 125, 140, 10, 11, 13, 114, 112, 199, 14, 15, 139, 141, 196, 197,
  // Queensland theatre, circus, cinema, prison and labyrinth
  169, 260, 275, 167, 168, 173, 174, 274, 276, 170, 277, 60, 279,
  // Snow garden at the river
  304,
  // Cemetery, battlefield and dungeon beyond the lift
  310, 312, 313, 316, 317, 323, 328, 314, 318, 319, 321, 325, 329, 320, 322, 324, 358, 326, 330, 327, 348,
  // Snow road, both paths to the valley, suspension bridge and White Gate
  331, 332, 333, 334, 335, 338, 337, 340, 336, 343, 341, 344, 342, 339,
  // White Castletown, Winterbell and the final descent
  345, 347, 409, 349, 351, 410, 346, 352, 357, 350, 359, 353, 354, 355, 356, 375, 376, 377, 360, 378, 361,
  362, 363, 364, 369, 365, 368, 370, 366, 371, 367, 372, 373, 374, 387, 392, 393, 394, 395, 396, 398, 399, 400, 401, 402,
  // Liddell house navigation via CE354 and CE357
  379, 380, 381, 382, 383, 384, 385, 386,
  // The other exit from 202, then the endgame branch from 110
  408, 49, 178, 273, 194, 179, 193,
];
