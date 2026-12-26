package com.urlaunched.android.logger.plugin;

import com.android.build.api.artifact.ScopedArtifact;
import com.android.build.api.variant.AndroidComponentsExtension;
import com.android.build.api.variant.ScopedArtifacts;
import com.android.build.api.variant.Variant;
import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.tasks.TaskProvider;

/**
 * Weaves the logger aspect into the classes of the release variants of an Android module.
 * It is written in Java, so it does not depend on the Kotlin version of the Gradle that runs it.
 */
public class LoggerPlugin implements Plugin<Project> {
    private static final String ASPECTJ = "org.aspectj:aspectjtools:1.9.27";

    @Override
    public void apply(Project project) {
        if (project.getState().getExecuted()) {
            throw new GradleException(
                "The logger plugin is applied too late in " + project + ". Apply it in the build file itself, not in "
                    + "afterEvaluate. A condition on the task name is not needed, only release classes are woven."
            );
        }

        project.getPlugins().withId("com.android.base", plugin -> weaveReleaseVariants(project));
        project.afterEvaluate(evaluated -> {
            if (!evaluated.getPlugins().hasPlugin("com.android.base")) {
                throw new GradleException("The logger plugin works only in Android modules, " + project + " is not one.");
            }
        });
    }

    private static void weaveReleaseVariants(Project project) {
        Configuration aspectj = project.getConfigurations().create("loggerAspectj", configuration -> {
            configuration.setCanBeConsumed(false);
            configuration.defaultDependencies(
                dependencies -> dependencies.add(project.getDependencies().create(ASPECTJ))
            );
        });

        AndroidComponentsExtension<?, ?, ?> components =
            project.getExtensions().getByType(AndroidComponentsExtension.class);
        components.onVariants(components.selector().withBuildType("release"), variant -> {
            Variant component = (Variant) variant;
            String name = component.getName();
            TaskProvider<WeaveLoggerTask> weave = project.getTasks().register(
                "weave" + Character.toUpperCase(name.charAt(0)) + name.substring(1) + "Logger",
                WeaveLoggerTask.class,
                task -> {
                    task.getAspectjClasspath().from(aspectj);
                    task.getCompileClasspath().from(component.getCompileClasspath());
                    task.getBootClasspath().from(components.getSdkComponents().getBootClasspath());
                }
            );

            component.getArtifacts()
                .forScope(ScopedArtifacts.Scope.PROJECT)
                .use(weave)
                .toTransform(
                    ScopedArtifact.CLASSES.INSTANCE,
                    WeaveLoggerTask::getJars,
                    WeaveLoggerTask::getDirectories,
                    WeaveLoggerTask::getOutput
                );
        });
    }
}