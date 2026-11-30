package dev.rocketify.plume.client.collision;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodHandle;
import org.junit.jupiter.api.Test;

class SableClipFlagsTest {
    /** Stands in for Sable's mixin interface. */
    public interface Flaggable {
        void setFlag(boolean value);
    }

    /** A target the "mixin" applied to. */
    public static final class Mixed implements Flaggable {
        boolean flag;

        @Override
        public void setFlag(boolean value) {
            flag = value;
        }
    }

    /** A target the "mixin" did not apply to. */
    public static final class Plain {
    }

    /** A class, not an interface, under the expected name. */
    public static class NotAnInterface {
        public void setFlag(boolean value) {
        }
    }

    public static final class ExtendsNotAnInterface extends NotAnInterface {
    }

    @Test
    void probeFindsAppliedInterfaceAndSetsFlag() throws Throwable {
        MethodHandle handle = SableClipFlags.probe(Flaggable.class.getName(), "setFlag", Mixed.class);
        assertNotNull(handle);
        Mixed target = new Mixed();
        handle.invokeExact(target, true);
        assertTrue(target.flag);
    }

    @Test
    void missingInterfaceIsUnavailable() {
        assertNull(SableClipFlags.probe("dev.example.Missing", "setFlag", Mixed.class));
    }

    @Test
    void missingMethodIsUnavailable() {
        assertNull(SableClipFlags.probe(Flaggable.class.getName(), "setRenamed", Mixed.class));
    }

    @Test
    void mixinNotAppliedIsUnavailable() {
        assertNull(SableClipFlags.probe(Flaggable.class.getName(), "setFlag", Plain.class));
    }

    @Test
    void nonInterfaceIsUnavailable() {
        assertNull(SableClipFlags.probe(NotAnInterface.class.getName(), "setFlag", ExtendsNotAnInterface.class));
    }
}
