package com.laosun.aluminium.op;

import com.laosun.aluminium.model.DotOption;

import java.util.List;

/**
 * Arguments of {@link ApplyRandomDotOp}.
 */
public record RandomDotArgs(List<DotOption> options) implements OpArgs {
}
