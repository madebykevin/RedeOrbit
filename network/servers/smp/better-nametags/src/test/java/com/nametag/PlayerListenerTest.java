package com.nametag;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.Test;

import java.lang.reflect.Proxy;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PlayerListenerTest {

    @Test
    public void detectsCrossWorldTeleportOnlyWhenWorldChanges() {
        World overworld = world("world");
        World nether = world("world_nether");

        assertTrue(PlayerListener.isCrossWorldTeleport(
            new Location(overworld, 0, 64, 0),
            new Location(nether, 0, 64, 0)
        ));

        assertFalse(PlayerListener.isCrossWorldTeleport(
            new Location(overworld, 0, 64, 0),
            new Location(overworld, 100, 70, 100)
        ));
    }

    @Test
    public void nullTeleportLocationsAreNotCrossWorldTeleports() {
        World overworld = world("world");

        assertFalse(PlayerListener.isCrossWorldTeleport(null, new Location(overworld, 0, 64, 0)));
        assertFalse(PlayerListener.isCrossWorldTeleport(new Location(overworld, 0, 64, 0), null));
    }

    @Test
    public void suspendedPlayersShouldNotHaveNametagRecreated() {
        assertFalse(PlayerListener.shouldHaveActiveNametag(true, false, false, true));
    }

    @Test
    public void eligiblePlayersShouldHaveNametagRecreated() {
        assertTrue(PlayerListener.shouldHaveActiveNametag(true, false, false, false));
    }

    @Test
    public void completedSameWorldTeleportsShouldResumeSuppressedNametags() {
        assertTrue(PlayerListener.shouldResumeSuppressedNametagAfterTeleport(false, true));
    }

    @Test
    public void completedCrossWorldTeleportsWaitForWorldChangeBeforeResuming() {
        assertFalse(PlayerListener.shouldResumeSuppressedNametagAfterTeleport(true, true));
    }

    private static World world(String name) {
        return (World) Proxy.newProxyInstance(
            PlayerListenerTest.class.getClassLoader(),
            new Class<?>[] {World.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getName" -> name;
                case "toString" -> name;
                case "equals" -> proxy == args[0];
                case "hashCode" -> System.identityHashCode(proxy);
                default -> throw new UnsupportedOperationException(method.getName());
            }
        );
    }
}
