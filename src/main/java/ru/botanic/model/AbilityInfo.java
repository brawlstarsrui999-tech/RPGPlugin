package ru.botanic.model;

import org.bukkit.Material;

import java.util.List;

public final class AbilityInfo {
    private final int level;
    private final String name;
    private final String branchLabel;
    private final Material icon;
    private final String typeLabel;
    private final boolean milestone;
    private final String activationHint;
    private final List<String> summaryLines;
    private final List<String> detailLines;

    public AbilityInfo(int level, String name, String branchLabel, Material icon, String typeLabel,
                       boolean milestone, String activationHint,
                       List<String> summaryLines, List<String> detailLines) {
        this.level = level;
        this.name = name;
        this.branchLabel = branchLabel;
        this.icon = icon;
        this.typeLabel = typeLabel;
        this.milestone = milestone;
        this.activationHint = activationHint;
        this.summaryLines = summaryLines;
        this.detailLines = detailLines;
    }

    public int getLevel() { return level; }
    public String getName() { return name; }
    public String getBranchLabel() { return branchLabel; }
    public Material getIcon() { return icon; }
    public String getTypeLabel() { return typeLabel; }
    public boolean isMilestone() { return milestone; }
    public String getActivationHint() { return activationHint; }
    public List<String> getSummaryLines() { return summaryLines; }
    public List<String> getDetailLines() { return detailLines; }

    public String prettyTitle() {
        String star = milestone ? "<gold>★</gold> " : "";
        return star + "<gradient:#B9FF8C:#4EE5A2><b>Ур. " + level + " • " + name + "</b></gradient>";
    }
}
