package com.neademo.web.shell;

import com.neademo.web.api.FleetStatus;

import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Lets a page controller declare {@code TimeRange range} or {@code FleetStatus fleet} as a
 * plain method parameter. The values are the ones {@link ShellAdvice} already put in the
 * model, so they are resolved once per request and the controller and template agree.
 */
public class ShellArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        Class<?> type = parameter.getParameterType();
        return type == TimeRange.class || type == FleetStatus.class;
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        String name = parameter.getParameterType() == TimeRange.class
                ? ShellAdvice.TIME_RANGE : ShellAdvice.FLEET_STATUS;
        return mavContainer.getModel().get(name);
    }
}
