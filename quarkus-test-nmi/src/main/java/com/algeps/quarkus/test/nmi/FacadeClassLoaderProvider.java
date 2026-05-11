package com.algeps.quarkus.test.nmi;

import static io.quarkus.test.junit.classloading.FacadeClassLoader.DISPLAY_NAME_PREFIX;
import static io.quarkus.test.junit.classloading.FacadeClassLoader.KEY_PREFIX;

import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.config.spi.ConfigProviderResolver;
import org.jboss.logging.Logger;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.platform.commons.support.AnnotationSupport;

import io.quarkus.bootstrap.BootstrapException;
import io.quarkus.bootstrap.app.CuratedApplication;
import io.quarkus.bootstrap.app.StartupAction;
import io.quarkus.bootstrap.classloading.QuarkusClassLoader;
import io.quarkus.bootstrap.resolver.AppModelResolverException;
import io.quarkus.test.junit.AppMakerHelper;
import io.quarkus.test.junit.QuarkusTestNMIExtension;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.junit.classloading.QuarkusTestConfigProviderResolver;

public final class FacadeClassLoaderProvider implements io.quarkus.test.common.FacadeClassLoaderProvider {
    private static final Logger log = Logger.getLogger(FacadeClassLoaderProvider.class);

    private static final String NO_PROFILE = "no-profile";
    public static final String VALUE = "value";

    private Class<? extends Annotation> quarkusTestNMIAnnotation;
    private Class<? extends Annotation> disabledAnnotation;
    private Class<? extends Annotation> disabledOnOsAnnotation;
    private Class<? extends Annotation> profileAnnotation;
    private Class<? extends Annotation> nestedAnnotation;
    private Class<? extends Annotation> extendWithAnnotation;
    private Class<? extends Annotation> registerExtensionAnnotation;
    private Method disabledOnOsAnnotationValue;
    private Method osIsCurrent;
    private final Map<String, QuarkusClassLoader> runtimeClassLoaders = new HashMap<>();

    @SuppressWarnings("unchecked")
    public FacadeClassLoaderProvider() {
        ClassLoader classLoader = Thread.currentThread().getContextClassLoader();

        try {
            extendWithAnnotation = (Class<? extends Annotation>) classLoader
                    .loadClass(ExtendWith.class.getName());
            quarkusTestNMIAnnotation = (Class<? extends Annotation>) classLoader
                    .loadClass(QuarkusTestNMI.class.getName());
            disabledAnnotation = (Class<? extends Annotation>) classLoader
                    .loadClass(Disabled.class.getName());
            disabledOnOsAnnotation = (Class<? extends Annotation>) classLoader
                    .loadClass(DisabledOnOs.class.getName());
            registerExtensionAnnotation = (Class<? extends Annotation>) classLoader
                    .loadClass(RegisterExtension.class.getName());
            profileAnnotation = (Class<? extends Annotation>) classLoader
                    .loadClass(TestProfile.class.getName());
            nestedAnnotation = (Class<? extends Annotation>) classLoader
                    .loadClass(Nested.class.getName());
            Class<?> osClass = classLoader.loadClass(OS.class.getName());
            disabledOnOsAnnotationValue = disabledOnOsAnnotation.getMethod("value");
            osIsCurrent = osClass.getMethod("isCurrentOs");
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            log.debug("Could not load annotations for FacadeClassLoaderProvider: " + e);
        }
    }

    @Override
    public ClassLoader getClassLoader(String name, ClassLoader parentClassLoader) {
        try {
            Class<?> inspectionClass = parentClassLoader.loadClass(name);
            if (isQuarkusNMITest(inspectionClass, parentClassLoader)) {
                Class<?> profile = getProfile(inspectionClass);
                return getOrCreateQuarkusClassLoader(profile, inspectionClass);
            }
        } catch (ClassNotFoundException e) {
            // ignored
        } catch (AppModelResolverException | BootstrapException | IOException | InvocationTargetException
                | NoSuchMethodException | InstantiationException | IllegalAccessException e) {
            throw new RuntimeException(e);
        }
        return null;
    }

    private boolean isQuarkusNMITest(Class<?> inspectionClass, ClassLoader classLoader) throws ClassNotFoundException {
        if (inspectionClass.isAnnotation()) {
            return false;
        }

        if (AnnotationSupport.isAnnotated(inspectionClass, disabledAnnotation) || isDisabledOnOs(inspectionClass)) {
            return false;
        }

        return hasQuarkusNmiTest(inspectionClass, classLoader);
    }

    private boolean isDisabledOnOs(Class<?> inspectionClass) {
        Optional<? extends Annotation> ma = AnnotationSupport.findAnnotation(inspectionClass, disabledOnOsAnnotation);
        if (ma.isPresent()) {
            Annotation a = ma.get();
            try {
                Object values = disabledOnOsAnnotationValue.invoke(a);
                if (values.getClass().isArray()) {
                    int length = Array.getLength(values);
                    for (int i = 0; i < length; i++) {
                        Object value = Array.get(values, i);
                        boolean matches = (boolean) osIsCurrent.invoke(value);
                        if (matches) {
                            return true;
                        }
                    }
                }
            } catch (IllegalAccessException | InvocationTargetException e) {
                throw new RuntimeException(e);
            }
        }
        return false;
    }

    private boolean hasQuarkusNmiTest(Class<?> inspectionClass, ClassLoader classLoader) throws ClassNotFoundException {
        boolean isQuarkusAtTopLevel = AnnotationSupport.isAnnotated(inspectionClass, quarkusTestNMIAnnotation)
                || registersQuarkusTestNMIExtensionWithExtendsWith(inspectionClass)
                || registersQuarkusTestNMIExtensionOnField(inspectionClass);

        if (isQuarkusAtTopLevel) {
            return true;
        } else {
            boolean isNested = AnnotationSupport.isAnnotated(inspectionClass, nestedAnnotation);
            if (isNested) {
                String parentName = inspectionClass.getName().substring(0,
                        inspectionClass.getName().lastIndexOf("$"));
                Class<?> inspectionParentClass = classLoader.loadClass(parentName);
                return hasQuarkusNmiTest(inspectionParentClass, classLoader);
            } else {
                return false;
            }
        }
    }

    private boolean registersQuarkusTestNMIExtensionWithExtendsWith(Class<?> inspectionClass) {
        Optional<? extends Annotation> a = AnnotationSupport.findAnnotation(inspectionClass, extendWithAnnotation);
        return (a.isPresent() && a.get().toString().contains(QuarkusTestNMIExtension.class.getName()));
    }

    private boolean registersQuarkusTestNMIExtensionOnField(Class<?> inspectionClass) {
        try {
            // We are looking for an instance of QuarkusTestNMIExtension with a @RegistersExtension annotation
            List<Field> fields = AnnotationSupport.findAnnotatedFields(inspectionClass, registerExtensionAnnotation,
                    f -> f.getType()
                            .getName()
                            .equals(QuarkusTestNMIExtension.class.getName()));
            return fields != null && !fields.isEmpty();
        } catch (NoClassDefFoundError e) {
            log.warn("Could not discover field annotations: " + e);
            return false;
        }
    }

    private static String getProfileKey(Class<?> profile) {
        final String profileName = profile != null ? profile.getName() : NO_PROFILE;
        return KEY_PREFIX + profileName;
    }

    private Class<?> getProfile(Class<?> inspectionClass)
            throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {
        Optional<? extends Annotation> profileDeclaration = AnnotationSupport.findAnnotation(inspectionClass,
                profileAnnotation);
        if (profileDeclaration.isEmpty()) {
            return null;
        }

        Method m = profileDeclaration.get()
                .getClass()
                .getMethod(VALUE);
        return (Class<?>) m.invoke(profileDeclaration.get());
    }

    private QuarkusClassLoader getOrCreateQuarkusClassLoader(Class<?> profile, Class<?> requiredTestClass)
            throws ClassNotFoundException, InvocationTargetException, InstantiationException, IllegalAccessException,
            NoSuchMethodException, AppModelResolverException, BootstrapException, IOException {
        String key = getProfileKey(profile);
        QuarkusClassLoader loader = runtimeClassLoaders.get(key);

        if (loader == null) {
            String displayName = DISPLAY_NAME_PREFIX + key;
            CuratedApplication curatedApplication = AppMakerHelper.makeCuratedApplication(
                    requiredTestClass, displayName, false);

            StartupAction startupAction;
            ClassLoader old = Thread.currentThread().getContextClassLoader();
            try {
                if (profile != null) {
                    Thread.currentThread().setContextClassLoader(profile.getClassLoader());
                }
                startupAction = AppMakerHelper.getStartupAction(requiredTestClass, curatedApplication, profile);
            } finally {
                Thread.currentThread().setContextClassLoader(old);
            }
            loader = startupAction.getClassLoader();
            initialiseTestConfig(loader);
            runtimeClassLoaders.put(key, loader);
        }
        return loader;
    }

    private static void initialiseTestConfig(ClassLoader loader) throws ClassNotFoundException, InstantiationException,
            IllegalAccessException, InvocationTargetException, NoSuchMethodException {
        Class<?> configProviderResolverClass = loader.loadClass(ConfigProviderResolver.class.getName());

        Class<?> testConfigProviderResolverClass = loader.loadClass(QuarkusTestConfigProviderResolver.class.getName());
        Object testConfigProviderResolver = testConfigProviderResolverClass.getDeclaredConstructor()
                .newInstance();

        configProviderResolverClass.getDeclaredMethod("setInstance", configProviderResolverClass)
                .invoke(null, testConfigProviderResolver);
    }
}
