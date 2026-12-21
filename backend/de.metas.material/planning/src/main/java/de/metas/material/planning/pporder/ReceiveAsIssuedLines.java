package de.metas.material.planning.pporder;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import lombok.EqualsAndHashCode;
import lombok.NonNull;
import lombok.ToString;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.PPOrderBOMLineId;

import javax.annotation.Nullable;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * The lines of one BOM (of a production order or of a product BOM) as {@link ReceiveAsIssuedLine}s,
 * with what "Receive as issued" needs to know about them.
 */
@EqualsAndHashCode
@ToString
public final class ReceiveAsIssuedLines
{
	private final ImmutableList<ReceiveAsIssuedLine> lines;
	@EqualsAndHashCode.Exclude @ToString.Exclude private final ImmutableList<ReceiveAsIssuedLine> rawLines;

	private ReceiveAsIssuedLines(@NonNull final Collection<ReceiveAsIssuedLine> lines)
	{
		this.lines = ImmutableList.copyOf(lines);

		final ImmutableSet<String> componentVariantGroups = componentVariantGroups(this.lines, ReceiveAsIssuedLine::getComponentType, ReceiveAsIssuedLine::getVariantGroup);
		this.rawLines = this.lines.stream()
				.filter(line -> isRawLine(line.getComponentType(), line.getVariantGroup(), componentVariantGroups))
				.collect(ImmutableList.toImmutableList());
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
		return rawLines;
	}

	public boolean isRawLine(@NonNull final PPOrderBOMLineId id)
	{
		return rawLines.stream().anyMatch(line -> PPOrderBOMLineId.equals(line.getId(), id));
	}

	/**
	 * The single definition of a raw line, for {@link #getRawLines()} and for whoever has to decide it before the {@link ReceiveAsIssuedLine}s exist.
	 *
	 * @param componentVariantGroups see {@link #componentVariantGroups(Collection, Function, Function)}
	 */
	public static boolean isRawLine(
			@NonNull final BOMComponentType componentType,
			@Nullable final String variantGroup,
			@NonNull final Set<String> componentVariantGroups)
	{
		return componentType.isComponent()
				|| (componentType.isVariant() && variantGroup != null && componentVariantGroups.contains(variantGroup));
	}

	/**
	 * @return the variant groups of the Component lines
	 */
	@NonNull
	public static <T> ImmutableSet<String> componentVariantGroups(
			@NonNull final Collection<T> lines,
			@NonNull final Function<T, BOMComponentType> componentTypeGetter,
			@NonNull final Function<T, String> variantGroupGetter)
	{
		return lines.stream()
				.filter(line -> componentTypeGetter.apply(line).isComponent())
				.map(variantGroupGetter)
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
	}

	public ImmutableList<ReceiveAsIssuedLine> getReceiveAsIssuedCoProductLines()
	{
		return lines.stream()
				.filter(ReceiveAsIssuedLine::isReceiveAsIssuedCoProduct)
				.collect(ImmutableList.toImmutableList());
	}
}
