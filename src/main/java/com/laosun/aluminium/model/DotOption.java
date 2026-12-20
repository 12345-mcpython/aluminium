package com.laosun.aluminium.model;

import com.google.gson.annotations.SerializedName;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * One choice of {@code APPLY_RANDOM_DOT}: the DoT element/name and its own magnitude spelling.
 */
@Getter
@NoArgsConstructor
public class DotOption {
    @SerializedName("element")
    private String element;
    @SerializedName("buff")
    private String buff;
    @SerializedName("scale")
    private String scale;
    @SerializedName("percent")
    private Double percent;
    @SerializedName("percent_from_skill_param")
    private String percentFromSkillParam;
    @SerializedName("cap_scale")
    private String capScale;
    @SerializedName("cap_percent")
    private Double capPercent;
    @SerializedName("cap_percent_from_skill_param")
    private String capPercentFromSkillParam;
}
