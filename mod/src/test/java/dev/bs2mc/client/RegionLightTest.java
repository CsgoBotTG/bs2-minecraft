package dev.bs2mc.client;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RegionLightTest {
    @Test void aPartitionShadesTheFarSideButLeavesTheDoorwayAndNearWallLit() {
        for (int id : new int[]{30,77,78}) {
            var room = RoomCeiling.at(id);
            var lamp = new RoomCeiling.Lamp(7,7);
            var field = new RegionLight(room,16,16,List.of(lamp),(x,y,z)->y==1 && (x==9 || x==4) && z>=6);
            int ambient = room.material().shade;
            assertNotEquals(ambient,field.colour(9,0,7));
            assertEquals(ambient,field.colour(10,0,7));
            assertEquals(ambient,field.colour(4,0,7));
            assertNotEquals(ambient,field.colour(10,0,4));
            var second = new RoomCeiling.Lamp(13,7);
            var both = new RegionLight(room,16,16,List.of(lamp,second),(x,y,z)->x==9 && y==1);
            assertNotEquals(ambient,both.colour(10,0,7));
        }
    }
}
