package com.urlaunched.android.logger.plugin;

import org.aspectj.ajdt.internal.core.builder.AjBuildManager;
import org.aspectj.bridge.IMessage;
import org.aspectj.bridge.MessageHandler;
import org.aspectj.tools.ajc.Main;
import org.gradle.api.GradleException;
import org.gradle.api.provider.ListProperty;
import org.gradle.workers.WorkAction;
import org.gradle.workers.WorkParameters;

import java.util.Arrays;
import java.util.stream.Collectors;

/** Runs in a class loader of its own, so AspectJ is not on the classpath of the build. */
public abstract class WeaveLoggerAction implements WorkAction<WeaveLoggerAction.Parameters> {
    public interface Parameters extends WorkParameters {
        ListProperty<String> getArguments();
    }

    @Override
    public void execute() {
        // Without it the .kotlin_module is lost, and other modules do not see the top level functions of this one
        AjBuildManager.COPY_INPATH_DIR_RESOURCES = true;

        MessageHandler messages = new MessageHandler(true);
        new Main().run(getParameters().getArguments().get().toArray(new String[0]), messages);

        IMessage[] errors = messages.getMessages(IMessage.ERROR, true);
        if (errors.length > 0) {
            throw new GradleException(
                Arrays.stream(errors).map(IMessage::toString)
                    .collect(Collectors.joining("\n", "AspectJ could not weave the logger:\n", ""))
            );
        }
    }
}