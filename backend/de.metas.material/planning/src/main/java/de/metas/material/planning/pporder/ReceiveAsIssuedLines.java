package de.metas.material.planning.pporder;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import lombok.EqualsAndHashCode;
import lombok.NonNull;
import lombok.ToString;
import org.eevolution.api.PPOrderBOMLineId;

import java.util.Collection;
import java.util.Objects;

/**
 * The lines of one BOM (of a production order or of a product BOM) as {@link ReceiveAsIssuedLine}s,
 * with what "Receive as issued" needs to know about them.
 */
@EqualsAndHashCode
@ToString
public final class ReceiveAsIssuedLines
{
	private final ImmutableList<ReceiveAsIssuedLine> lines;

	private ReceiveAsIssuedLines(@NonNull final Collection<ReceiveAsIssuedLine> lines)
	{
		this.lines = ImmutableList.copyOf(lines);
	}

	public static ReceiveAsIssuedLines of(@NonNull final Collection<ReceiveAsIssuedLine> lines)
	{
		return new ReceiveAsIssuedLines(lines);
	}

	/**
	 * The raw lines, whose issues feed the co-/by-product lines: the Component lines and the Variant lines that stand in for one of them,
	 * i.e. whose variant group is the one of a Component line. Another Variant line (e.g. the variant of a packing line) is no raw line.
	 */
	public ImmutableList<ReceiveAsIssuedLine> getRawLines()
	{
		final ImmutableSet<String> componentVariantGroups = lines.stream()
				.filter(line -> line.getComponentType().isComponent())
				.map(ReceiveAsIssuedLine::getVariantGroup)
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());

		return lines.stream()
				.filter(line -> line.getComponentType().isComponent()
						|| (line.getComponentType().isVariant() && line.getVariantGroup() != null && componentVariantGroups.contains(line.getVariantGroup())))
				.collect(ImmutableList.toImmutableList());
	}

	public boolean isRawLine(@NonNull final PPOrderBOMLineId id)
	{
		return getRawLines().stream().anyMatch(line -> PPOrderBOMLineId.equals(line.getId(), id));
	}

	public ImmutableList<ReceiveAsIssuedLine> getReceiveAsIssuedCoProductLines()
	{
		return lines.stream()
				.filter(ReceiveAsIssuedLine::isReceiveAsIssuedCoProduct)
				.collect(ImmutableList.toImmutableList());
	}
}
