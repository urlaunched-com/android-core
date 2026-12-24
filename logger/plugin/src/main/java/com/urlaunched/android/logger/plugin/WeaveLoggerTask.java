package com.urlaunched.android.logger.plugin;

import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.Directory;
import org.gradle.api.file.RegularFile;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Classpath;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.TaskAction;
import org.gradle.workers.WorkerExecutor;

import javax.inject.Inject;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.zip.ZipFile;

/** Passes the classes of a variant through the compiler of AspectJ. */
@CacheableTask
public abstract class WeaveLoggerTask extends DefaultTask {
    private static final String ASPECT = "com/urlaunched/android/logger/aspect/KotlinAspect.class";

    @Classpath
    public abstract ListProperty<RegularFile> getJars();

    @Classpath
    public abstract ListProperty<Directory> getDirectories();

    @Classpath
    public abstract ConfigurableFileCollection getCompileClasspath();

    @Classpath
    public abstract ConfigurableFileCollection getBootClasspath();

    @Classpath
    public abstract ConfigurableFileCollection getAspectjClasspath();

    @OutputFile
    public abstract RegularFileProperty getOutput();

    @Inject
    protected abstract WorkerExecutor getWorkerExecutor();

    @TaskAction
    public void weave() {
        List<File> classes = new ArrayList<>();
        getDirectories().get().forEach(directory -> classes.add(directory.getAsFile()));
        getJars().get().forEach(jar -> classes.add(jar.getAsFile()));
        classes.removeIf(file -> !file.exists());

        List<File> libraries = new ArrayList<>(getCompileClasspath().getFiles());
        List<File> aspects = libraries.stream().filter(WeaveLoggerTask::hasAspect).collect(Collectors.toList());
        if (aspects.isEmpty() && classes.stream().noneMatch(WeaveLoggerTask::hasAspect)) {
            throw new GradleException(
                "The logger aspect is not in the compile classpath. Add the artifact loger-aspect to the dependencies: "
                    + "releaseImplementation \"com.github.urlaunched-com.android-core:loger-aspect:<version>\""
            );
        }

        // The aspect uses the runtime classes of AspectJ, they are in its tools too
        libraries.addAll(getAspectjClasspath().getFiles());

        getWorkerExecutor()
            .classLoaderIsolation(spec -> spec.getClasspath().from(getAspectjClasspath()))
            .submit(WeaveLoggerAction.class, parameters -> parameters.getArguments().set(List.of(
                "-inpath", path(classes),
                "-aspectpath", path(aspects),
                "-classpath", path(libraries),
                "-bootclasspath", getBootClasspath().getAsPath(),
                "-outjar", getOutput().get().getAsFile().getPath(),
                "-17", "-proc:none", "-Xlint:ignore"
            )));
    }

    private static String path(List<File> files) {
        return files.stream().map(File::getPath).collect(Collectors.joining(File.pathSeparator));
    }

    private static boolean hasAspect(File file) {
        if (file.isDirectory()) return new File(file, ASPECT).exists();
        if (!file.getName().endsWith(".jar")) return false;

        try (ZipFile zip = new ZipFile(file)) {
            return zip.getEntry(ASPECT) != null;
        } catch (IOException exception) {
            throw new GradleException("Can't read " + file, exception);
        }
    }
}