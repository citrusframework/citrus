/*
 * Copyright the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.citrusframework.docker.actions;

import java.io.File;
import java.util.Collections;
import java.util.UUID;

import com.github.dockerjava.api.command.*;
import com.github.dockerjava.api.model.AccessMode;
import com.github.dockerjava.api.model.Bind;
import com.github.dockerjava.api.model.BuildResponseItem;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.Ports;
import com.github.dockerjava.api.model.PullResponseItem;
import com.github.dockerjava.api.model.ResponseItem;
import com.github.dockerjava.api.model.SELContext;
import com.github.dockerjava.api.model.Volume;
import com.github.dockerjava.api.model.WaitResponse;
import org.citrusframework.dsl.TestActionSupport;
import org.citrusframework.docker.client.DockerClient;
import org.citrusframework.docker.command.ContainerCreate;
import org.citrusframework.docker.command.Info;
import org.citrusframework.docker.message.DockerMessageHeaders;
import org.citrusframework.spi.Resources;
import org.citrusframework.junit.jupiter.AbstractUnitTest;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

public class DockerExecuteActionTest extends AbstractUnitTest implements TestActionSupport {

    private final com.github.dockerjava.api.DockerClient dockerClient = Mockito.mock(com.github.dockerjava.api.DockerClient.class);

    private final DockerClient client = new DockerClient();

    private final DockerExecuteAction.Builder docker = new DockerExecuteAction.Builder();

    @BeforeEach
    public void setup() {
        client.getEndpointConfiguration().setDockerClient(dockerClient);
    }

    @Test
    public void testCustomCommand() {
        InfoCmd command = Mockito.mock(InfoCmd.class);
        com.github.dockerjava.api.model.Info result = new com.github.dockerjava.api.model.Info();

        reset(dockerClient, command);

        when(dockerClient.infoCmd()).thenReturn(command);
        when(command.exec()).thenReturn(result);

        DockerExecuteAction action = docker
                .client(client)
                .command(new Info())
                .build();
        action.execute(context);

        Assertions.assertEquals(result, action.getCommand().getCommandResult());

    }

    @Test
    public void testInfo() {
        InfoCmd command = Mockito.mock(InfoCmd.class);
        com.github.dockerjava.api.model.Info result = new com.github.dockerjava.api.model.Info();

        reset(dockerClient, command);

        when(dockerClient.infoCmd()).thenReturn(command);
        when(command.exec()).thenReturn(result);

        DockerExecuteAction action = docker
                .client(client)
                .info()
                .build();
        action.execute(context);

        Assertions.assertEquals(result, action.getCommand().getCommandResult());

    }

    @Test
    public void testPing() {
        PingCmd command = Mockito.mock(PingCmd.class);

        reset(dockerClient, command);

        when(dockerClient.pingCmd()).thenReturn(command);

        DockerExecuteAction action = docker
                .client(client)
                .ping()
                .build();
        action.execute(context);

        Assertions.assertEquals("success", ((ResponseItem)action.getCommand().getCommandResult()).getStatus());

    }

    @Test
    public void testVersion() {
        VersionCmd command = Mockito.mock(VersionCmd.class);
        com.github.dockerjava.api.model.Version result = new com.github.dockerjava.api.model.Version();

        reset(dockerClient, command);

        when(dockerClient.versionCmd()).thenReturn(command);
        when(command.exec()).thenReturn(result);

        DockerExecuteAction action = docker
                .client(client)
                .version()
                .build();
        action.execute(context);

        Assertions.assertEquals(result, action.getCommand().getCommandResult());

    }

    @Test
    public void testCreate() {
        CreateContainerCmd command = Mockito.mock(CreateContainerCmd.class);
        CreateContainerResponse response = new CreateContainerResponse();
        response.setId(UUID.randomUUID().toString());

        reset(dockerClient, command);

        when(dockerClient.createContainerCmd("image_create")).thenReturn(command);
        when(command.withName("my_container")).thenReturn(command);
        when(command.exec()).thenReturn(response);

        DockerExecuteAction action = docker
                .client(client)
                .create()
                    .image("image_create")
                    .name("myContainer")
                .build();
        action.execute(context);

        Assertions.assertEquals(response, action.getCommand().getCommandResult());
        Assertions.assertEquals(response.getId(), context.getVariable(DockerMessageHeaders.CONTAINER_ID));

    }

    @Test
    public void testCreateWithPortsInstance() {
        CreateContainerCmd command = Mockito.mock(CreateContainerCmd.class);
        HostConfig hostConfig = Mockito.mock(HostConfig.class);
        CreateContainerResponse response = new CreateContainerResponse();
        response.setId(UUID.randomUUID().toString());

        reset(dockerClient, command);

        when(dockerClient.createContainerCmd("image_create")).thenReturn(command);
        when(command.getHostConfig()).thenReturn(hostConfig);
        when(command.exec()).thenReturn(response);

        Ports ports = new Ports();
        ports.bind(ExposedPort.tcp(8080), Ports.Binding.bindPort(80));

        ContainerCreate create = new ContainerCreate().image("image_create").name("myContainer");
        create.getParameters().put("port-bindings", ports);

        DockerExecuteAction action = docker.client(client).command(create).build();
        action.execute(context);

        verify(hostConfig, times(1)).withPortBindings(any(Ports.class));
        verify(hostConfig).withPortBindings(same(ports));
    }

    @Test
    public void testCreateNoName() {
        CreateContainerCmd command = Mockito.mock(CreateContainerCmd.class);
        InspectContainerCmd inspectCommand = Mockito.mock(InspectContainerCmd.class);

        InspectContainerResponse inspectResponse = Mockito.mock(InspectContainerResponse.class);
        CreateContainerResponse response = new CreateContainerResponse();
        response.setId(UUID.randomUUID().toString());

        reset(dockerClient, command, inspectCommand, inspectResponse);

        when(dockerClient.createContainerCmd("image_create")).thenReturn(command);
        when(dockerClient.inspectContainerCmd(response.getId())).thenReturn(inspectCommand);
        when(command.exec()).thenReturn(response);
        when(inspectCommand.exec()).thenReturn(inspectResponse);
        when(inspectResponse.getName()).thenReturn("/my_container");

        DockerExecuteAction action = docker
                .client(client)
                .create()
                    .image("image_create")
                .build();
        action.execute(context);

        Assertions.assertEquals(response, action.getCommand().getCommandResult());
        Assertions.assertEquals(response.getId(), context.getVariable(DockerMessageHeaders.CONTAINER_ID));
        Assertions.assertEquals("my_container", context.getVariable(DockerMessageHeaders.CONTAINER_NAME));

    }

    @Test
    public void testCreateWithEnvArgs() {
    	CreateContainerCmd command = Mockito.mock(CreateContainerCmd.class);
    	CreateContainerResponse response = Mockito.mock(CreateContainerResponse.class);

    	reset(dockerClient, command);

    	when(client.getEndpointConfiguration().getDockerClient().createContainerCmd(anyString())).thenReturn(command);
    	when(command.exec()).thenReturn(response);
    	when(response.getId()).thenReturn(UUID.randomUUID().toString());
    	when(dockerClient.createContainerCmd("image_create")).thenReturn(command);

    	String[] containerEnvVars = {"VAR_1=value_1","VAR_2=value_2","VAR_3=value_3"};

    	DockerExecuteAction containerCreateAction = new DockerExecuteAction.Builder()
    		.client(client)
    		.create()
                .image("image_create")
                .name("myContainer")
                .env("VAR_1=value_1","VAR_2=value_2","VAR_3=value_3")
    		.build();
    	containerCreateAction.execute(context);

    	ArgumentCaptor<String[]> argumentCaptor = ArgumentCaptor.forClass(String[].class);
    	verify(command).withEnv(argumentCaptor.capture());
    	String[] capturedArguments = (String[]) argumentCaptor.getValue();

        Assertions.assertEquals(containerEnvVars.length, capturedArguments.length);
    	for(int i=0; i<containerEnvVars.length; i++) {
        Assertions.assertEquals(containerEnvVars[i], capturedArguments[i]);
    	}
    }

    @Test
    public void testCreateWithVolumeArgs() {
    	CreateContainerCmd command = Mockito.mock(CreateContainerCmd.class);
    	CreateContainerResponse response = Mockito.mock(CreateContainerResponse.class);

    	reset(dockerClient, command);

    	when(client.getEndpointConfiguration().getDockerClient().createContainerCmd(anyString())).thenReturn(command);
    	when(command.exec()).thenReturn(response);
    	when(response.getId()).thenReturn(UUID.randomUUID().toString());
    	when(dockerClient.createContainerCmd("image_create")).thenReturn(command);

    	Volume[] containerVolumes = {
	    		new Volume("/source/dir/one:/destination/dir/one"),
	    		new Volume("/source/dir/two:/destination/dir/two"),
	    		new Volume("/source/dir/three:/destination/dir/three")
    		};

    	DockerExecuteAction containerCreateAction = new DockerExecuteAction.Builder()
    		.client(client)
    		.create()
    			.image("image_create")
    			.name("myContainer")
    			.volumes(
    				new Volume("/source/dir/one:/destination/dir/one"),
		    		new Volume("/source/dir/two:/destination/dir/two"),
		    		new Volume("/source/dir/three:/destination/dir/three")
		    		)
    		.build();
    	containerCreateAction.execute(context);

    	ArgumentCaptor<Volume[]> argumentCaptor = ArgumentCaptor.forClass(Volume[].class);
    	verify(command).withVolumes(argumentCaptor.capture());
    	Volume[] capturedArguments = (Volume[]) argumentCaptor.getValue();

        Assertions.assertEquals(containerVolumes.length, capturedArguments.length);
    	for(int i=0; i<containerVolumes.length; i++) {
        Assertions.assertEquals(containerVolumes[i], capturedArguments[i]);
    	}

    }

    @Test
    public void testCreateWithBinds() {
        CreateContainerCmd command = Mockito.mock(CreateContainerCmd.class);
        CreateContainerResponse response = new CreateContainerResponse();
        response.setId(UUID.randomUUID().toString());

        reset(dockerClient, command);

        when(dockerClient.createContainerCmd("image_create")).thenReturn(command);
        when(command.exec()).thenReturn(response);

        context.setVariable("hostDir", "/opt/data");

        DockerExecuteAction action = docker
                .client(client)
                .create()
                    .image("image_create")
                    .name("myContainer")
                    .binds("${hostDir}:/data:ro,z", "/var/log:/logs")
                .build();
        action.execute(context);

        ArgumentCaptor<HostConfig> hostConfig = ArgumentCaptor.forClass(HostConfig.class);
        verify(command).withHostConfig(hostConfig.capture());
        Assertions.assertArrayEquals(new Bind[] {
                new Bind("/opt/data", new Volume("/data"), AccessMode.ro, SELContext.shared),
                new Bind("/var/log", new Volume("/logs"))
        }, hostConfig.getValue().getBinds());
        verify(command, never()).withVolumes(any(Volume[].class));
    }

    @Test
    public void testCreateWithBindInstances() {
        CreateContainerCmd command = Mockito.mock(CreateContainerCmd.class);
        HostConfig hostConfig = new HostConfig();
        CreateContainerResponse response = new CreateContainerResponse();
        response.setId(UUID.randomUUID().toString());

        reset(dockerClient, command);

        when(dockerClient.createContainerCmd("image_create")).thenReturn(command);
        when(command.getHostConfig()).thenReturn(hostConfig);
        when(command.exec()).thenReturn(response);

        Bind[] binds = {
                new Bind("/opt/data", new Volume("/data"), AccessMode.ro),
                new Bind("/var/log", new Volume("/logs"))
        };

        DockerExecuteAction action = docker
                .client(client)
                .create()
                    .image("image_create")
                    .name("myContainer")
                    .binds(binds)
                .build();
        action.execute(context);

        Assertions.assertArrayEquals(binds, hostConfig.getBinds());
        verify(command, never()).withHostConfig(any(HostConfig.class));
    }

    @Test
    public void testCreateWithBindsFromString() {
        CreateContainerCmd command = Mockito.mock(CreateContainerCmd.class);
        HostConfig hostConfig = new HostConfig();
        CreateContainerResponse response = new CreateContainerResponse();
        response.setId(UUID.randomUUID().toString());

        reset(dockerClient, command);

        when(dockerClient.createContainerCmd("image_create")).thenReturn(command);
        when(command.getHostConfig()).thenReturn(hostConfig);
        when(command.exec()).thenReturn(response);

        context.setVariable("hostBinds", "/opt/data:/data:ro,Z; /var/log:/logs");

        ContainerCreate create = new ContainerCreate().image("image_create").name("myContainer");
        create.getParameters().put("binds", "${hostBinds};/tmp/cache:/cache:rw;");

        DockerExecuteAction action = docker.client(client).command(create).build();
        action.execute(context);

        Assertions.assertArrayEquals(new Bind[] {
                new Bind("/opt/data", new Volume("/data"), AccessMode.ro, SELContext.single),
                new Bind("/var/log", new Volume("/logs")),
                new Bind("/tmp/cache", new Volume("/cache"), AccessMode.rw)
        }, hostConfig.getBinds());
    }

    @Test
    public void testInspectContainer() {
        InspectContainerCmd command = Mockito.mock(InspectContainerCmd.class);
        InspectContainerResponse response = new InspectContainerResponse();

        reset(dockerClient, command);

        when(dockerClient.inspectContainerCmd("container_inspect")).thenReturn(command);
        when(command.exec()).thenReturn(response);

        DockerExecuteAction action = docker
                .client(client)
                .inspect()
                    .container("container_inspect")
                .build();
        action.execute(context);

        Assertions.assertEquals(response, action.getCommand().getCommandResult());

    }

    @Test
    public void testInspectImage() {
        InspectImageCmd command = Mockito.mock(InspectImageCmd.class);
        InspectImageResponse response = new InspectImageResponse();

        reset(dockerClient, command);

        when(dockerClient.inspectImageCmd("image_inspect")).thenReturn(command);
        when(command.exec()).thenReturn(response);

        DockerExecuteAction action = docker
                .client(client)
                .inspectImage()
                .image("image_inspect")
                .build();
        action.execute(context);

        Assertions.assertEquals(response, action.getCommand().getCommandResult());

    }

    @Test
    public void testRemoveContainer() {
        RemoveContainerCmd command = Mockito.mock(RemoveContainerCmd.class);

        reset(dockerClient, command);

        when(dockerClient.removeContainerCmd("container_inspect")).thenReturn(command);

        DockerExecuteAction action = docker
                .client(client)
                .remove()
                    .container("container_inspect")
                .build();
        action.execute(context);

        Assertions.assertEquals("success", ((ResponseItem)action.getCommand().getCommandResult()).getStatus());

    }

    @Test
    public void testRemoveImage() {
        RemoveImageCmd command = Mockito.mock(RemoveImageCmd.class);

        reset(dockerClient, command);

        when(dockerClient.removeImageCmd("image_remove")).thenReturn(command);

        DockerExecuteAction action = docker
                .client(client)
                .removeImage()
                    .image("image_remove")
                .build();
        action.execute(context);

        Assertions.assertEquals("success", ((ResponseItem)action.getCommand().getCommandResult()).getStatus());

    }

    @Test
    public void testStartContainer() {
        StartContainerCmd command = Mockito.mock(StartContainerCmd.class);

        reset(dockerClient, command);

        when(dockerClient.startContainerCmd("container_start")).thenReturn(command);

        DockerExecuteAction action = docker
                .client(client)
                .start()
                    .container("container_start")
                .build();
        action.execute(context);

        Assertions.assertEquals("success", ((ResponseItem)action.getCommand().getCommandResult()).getStatus());

    }

    @Test
    public void testStopContainer() {
        StopContainerCmd command = Mockito.mock(StopContainerCmd.class);

        reset(dockerClient, command);

        when(dockerClient.stopContainerCmd("container_stop")).thenReturn(command);

        DockerExecuteAction action = docker
                .client(client)
                .stop()
                    .container("container_stop")
                .build();
        action.execute(context);

        Assertions.assertEquals("success", ((ResponseItem)action.getCommand().getCommandResult()).getStatus());

    }

    @Test
    public void testWaitContainer() {
        WaitContainerCmd command = Mockito.mock(WaitContainerCmd.class);
        final WaitResponse responseItem = Mockito.mock(WaitResponse.class);

        reset(dockerClient, command);

        when(dockerClient.waitContainerCmd("container_wait")).thenReturn(command);
        doAnswer((Answer<WaitContainerResultCallback>) invocation -> {
            WaitContainerResultCallback resultCallback = (WaitContainerResultCallback) invocation.getArguments()[0];

            resultCallback.onNext(responseItem);
            resultCallback.onComplete();

            return resultCallback;
        }).when(command).exec(any(WaitContainerResultCallback.class));

        DockerExecuteAction action = docker
                .client(client)
                .waitFor()
                    .container("container_wait")
                .build();
        action.execute(context);

        Assertions.assertEquals(0, ((WaitResponse)action.getCommand().getCommandResult()).getStatusCode());

    }

    @Test
    public void testPullImage() {
        PullImageCmd command = Mockito.mock(PullImageCmd.class);
        final PullResponseItem responseItem = Mockito.mock(PullResponseItem.class);

        reset(dockerClient, command, responseItem);

        when(dockerClient.pullImageCmd("image_pull")).thenReturn(command);
        when(responseItem.getStatus()).thenReturn("Success");
        when(responseItem.isPullSuccessIndicated()).thenReturn(true);
        when(command.withTag("image_tag")).thenReturn(command);
        doAnswer((Answer<PullImageResultCallback>) invocation -> {
            PullImageResultCallback resultCallback = (PullImageResultCallback) invocation.getArguments()[0];

            resultCallback.onNext(responseItem);
            resultCallback.onComplete();

            return resultCallback;
        }).when(command).exec(any(PullImageResultCallback.class));

        DockerExecuteAction action = docker
                .client(client)
                .pullImage()
                    .image("image_pull").tag("image_tag")
                .build();
        action.execute(context);

        Assertions.assertEquals(responseItem, action.getCommand().getCommandResult());

    }

    @Test
    public void testBuildImage() {
        BuildImageCmd command = Mockito.mock(BuildImageCmd.class);
        final BuildResponseItem responseItem = Mockito.mock(BuildResponseItem.class);

        reset(dockerClient, command, responseItem);

        when(dockerClient.buildImageCmd()).thenReturn(command);
        when(responseItem.isBuildSuccessIndicated()).thenReturn(true);
        when(responseItem.getImageId()).thenReturn("new_image");
        when(command.withDockerfile(any(File.class))).thenReturn(command);
        when(command.withTags(Collections.singleton("latest"))).thenReturn(command);
        doAnswer((Answer<BuildImageResultCallback>) invocation -> {
            BuildImageResultCallback resultCallback = (BuildImageResultCallback) invocation.getArguments()[0];

            resultCallback.onNext(responseItem);
            resultCallback.onComplete();

            return resultCallback;
        }).when(command).exec(any(BuildImageResultCallback.class));

        DockerExecuteAction action = docker
                .client(client)
                .buildImage()
                    .dockerFile(Resources.fromClasspath("org/citrusframework/docker/Dockerfile"))
                    .tag("new_image:latest")
                .build();
        action.execute(context);

        Assertions.assertEquals(responseItem, action.getCommand().getCommandResult());
        Assertions.assertEquals("new_image", context.getVariable(DockerMessageHeaders.IMAGE_ID));

    }

    @Test
    public void testBuildImageQuietDoesNotDisableCache() {
        BuildImageCmd command = Mockito.mock(BuildImageCmd.class);
        BuildResponseItem responseItem = Mockito.mock(BuildResponseItem.class);

        reset(dockerClient, command, responseItem);

        when(dockerClient.buildImageCmd()).thenReturn(command);
        when(responseItem.isBuildSuccessIndicated()).thenReturn(true);
        when(responseItem.getImageId()).thenReturn("new_image");
        doAnswer((Answer<BuildImageResultCallback>) invocation -> {
            BuildImageResultCallback resultCallback = (BuildImageResultCallback) invocation.getArguments()[0];

            resultCallback.onNext(responseItem);
            resultCallback.onComplete();

            return resultCallback;
        }).when(command).exec(any(BuildImageResultCallback.class));

        DockerExecuteAction action = docker
                .client(client)
                .buildImage()
                    .quiet(true)
                .build();
        action.execute(context);

        verify(command).withQuiet(true);
        verify(command, never()).withNoCache(true);
    }
}
