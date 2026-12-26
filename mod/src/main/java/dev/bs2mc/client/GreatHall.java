package dev.bs2mc.client;

import dev.bs2mc.client.CityBackdrop.Panel;
import java.util.ArrayList;
import java.util.List;

/** Rooms whose walkable galleries or stage require an individually fitted roof. Coordinates in blocks. */
enum GreatHall {
    MANOR(35,70,18), KITCHEN(30,30,7),
    MARKET(55,20,13), FREEZER(40,20,7), RIPON(60,70,32), ATRIUM(30,35,13), THRONE(21,33,13),
    FOYER(39,35,34), THEATRE(35,40,22), CIRCUS(25,22,26),
    KEEP(41,30,31), NURSERY(25,20,8);

    final int width, length, height;
    GreatHall(int width, int length, int height) {
        this.width = width;
        this.length = length;
        this.height = height;
    }

    static GreatHall at(int id, int width, int length) {
        GreatHall hall = switch (id) {
            case 34 -> RIPON;
            case 75 -> MANOR;
            case 80 -> KITCHEN;
            case 91 -> MARKET;
            case 92 -> FREEZER;
            case 135 -> ATRIUM;
            case 137 -> THRONE;
            case 165 -> FOYER;
            case 167 -> THEATRE;
            case 174 -> CIRCUS;
            case 170 -> KEEP;
            case 172 -> NURSERY;
            default -> null;
        };
        return hall != null && hall.width == width && hall.length == length ? hall : null;
    }

    VaultMesh build() {
        var panels = new ArrayList<Panel>();
        var mesh = new VaultMesh(panels);
        switch (this) {
            case RIPON -> RiponVault.build(mesh);
            case MARKET -> Billingsgate.market(mesh);
            case MANOR -> DuchessHouse.gallery(mesh);
            case KITCHEN -> DuchessHouse.kitchen(mesh);
            case FREEZER -> Billingsgate.freezer(mesh);
            case FOYER -> QueenslandStage.foyer(mesh);
            case THEATRE -> QueenslandStage.theatre(mesh);
            case CIRCUS -> QueenslandStage.circus(mesh);
            case KEEP -> RedKeep.build(mesh);
            case NURSERY -> NurseryCeiling.build(mesh);
            case THRONE, ATRIUM -> RedCastle.build(mesh,this==THRONE);
        }
        return new VaultMesh(List.copyOf(panels),List.copyOf(mesh.lamps()));
    }

    // One colour per shared block corner, baked only while meshing. No lights or blocks on the server.
    int light(int x, int y, int z) {
        return switch (this) {
            case RIPON -> RiponVault.light(x,y,z);
            case MARKET -> Billingsgate.light(x,y,z);
            case MANOR -> DuchessHouse.light(x,y,z);
            case KITCHEN -> DuchessHouse.kitchenLight(x,z);
            case FREEZER -> Billingsgate.frost(x,y,z);
            case NURSERY -> NurseryCeiling.light(x,z);
            case KEEP -> RedKeep.light(x,z);
            case FOYER, THEATRE, CIRCUS -> QueenslandStage.light(this,x,y,z);
            case THRONE, ATRIUM -> RedCastle.light(this==THRONE,x,y,z);
        };
    }
}
