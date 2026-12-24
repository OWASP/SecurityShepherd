package org.owasp.mobileshepherd;

import org.owasp.mobileshepherd.ui.lessons.reverseengineering.ReverseEngineeringLessonFragment;
import org.junit.Test;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import static org.junit.Assert.*;

/**
 * Unit tests for ReverseEngineeringLessonFragment (Reverse Engineering Lesson)
 */
public class ReverseEngineeringLessonTest {

    @Test
    public void lesson_ClassExists() {
        assertNotNull("ReverseEngineeringLessonFragment class should exist", ReverseEngineeringLessonFragment.class);
    }

    @Test
    public void lesson_FragmentExtendsAndroidXFragment() {
        assertTrue("ReverseEngineeringLessonFragment should extend androidx Fragment",
                androidx.fragment.app.Fragment.class.isAssignableFrom(ReverseEngineeringLessonFragment.class));
    }

    @Test
    public void lesson_HasCurrentKeyField() throws Exception {
        // currentKey is now provided by the shared BaseModuleFragment, so it is an
        // inherited field rather than one declared directly on the lesson fragment.
        Field keyField = findField(ReverseEngineeringLessonFragment.class, "currentKey");
        assertNotNull("currentKey field should exist on the fragment or a superclass", keyField);
        assertEquals("currentKey should be of type String", String.class, keyField.getType());
        assertFalse("currentKey should be an instance field",
                Modifier.isStatic(keyField.getModifiers()));
    }

    /** Finds a declared field by name on {@code type} or any of its superclasses. */
    private static Field findField(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // keep walking up the hierarchy
            }
        }
        return null;
    }

    @Test
    public void lesson_HasBindingField() throws Exception {
        Field bindingField = ReverseEngineeringLessonFragment.class.getDeclaredField("binding");
        assertNotNull("binding field should exist", bindingField);
        assertFalse("binding should be an instance field",
                Modifier.isStatic(bindingField.getModifiers()));
    }

    @Test
    public void lesson_OnCreateViewMethodExists() throws Exception {
        Method method = ReverseEngineeringLessonFragment.class.getMethod("onCreateView",
                android.view.LayoutInflater.class,
                android.view.ViewGroup.class,
                android.os.Bundle.class);
        assertNotNull("onCreateView method should exist", method);
    }

    @Test
    public void lesson_HasAtLeastTwoFields() {
        Field[] fields = ReverseEngineeringLessonFragment.class.getDeclaredFields();
        assertTrue("ReverseEngineeringLessonFragment should have at least 2 declared fields",
                fields.length >= 2);
    }
}
