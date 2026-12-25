package com.awp.workflow;

import org.springframework.stereotype.Component;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.List;

@Component
public class WorkflowProviderRegistry {
    private final Map<String, WorkflowProvider> providers;
    public WorkflowProviderRegistry(List<WorkflowProvider> providers) {
        this.providers = providers.stream().collect(Collectors.toUnmodifiableMap(
                provider -> {
                    ProviderType type = AnnotatedElementUtils.findMergedAnnotation(
                            AopUtils.getTargetClass(provider), ProviderType.class);
                    if (type == null) throw new IllegalStateException("Workflow provider is missing @ProviderType: "
                            + AopUtils.getTargetClass(provider).getName());
                    return type.value();
                }, Function.identity()));
    }
    public WorkflowProvider resolve(String providerType) {
        WorkflowProvider provider = providers.get(providerType);
        if (provider == null) throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED,
                "Workflow provider is not configured: " + providerType);
        return provider;
    }
}
