package de.metas.cucumber.stepdefs;

import de.metas.common.util.CoalesceUtil;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import javax.annotation.Nullable;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

@Value
@Builder
public class ValueAndName
{
	private static final AtomicLong lastUniqueMillis = new AtomicLong();

	@NonNull String value;
	@NonNull String name;

	public static ValueAndName ofValue(@NonNull final String value) {return builder().value(value).name(value).build();}

	public static ValueAndName ofName(@NonNull final String name) {return builder().value(name).name(name).build();}

	public static ValueAndName ofValueAndName(@NonNull final String value, @NonNull final String name) {return builder().value(value).name(name).build();}

	@NonNull
	public static Optional<ValueAndName> ofNullableValueAndName(@Nullable final String value, @Nullable final String name)
	{
		if (value == null && name == null)
		{
			return Optional.empty();
		}
		if (value != null && name != null)
		{
			return Optional.of(ofValueAndName(value, name));
		}
		final String firstNonNullValue = CoalesceUtil.coalesceNotNull(value, name);
		return Optional.of(builder()
				.value(firstNonNullValue)
				.name(firstNonNullValue)
				.build());
	}

	public static ValueAndName unique() {return unique(null);}

	/**
	 * Never returns the same name twice within a test run, also if called several times in one millisecond: step definitions
	 * look up existing records by name, so with the same name two rows would become one record.
	 * The uniqueness comes from the timestamp and not from a suffix, because the name together with the prefix has to fit into columns of 40 characters.
	 */
	public static ValueAndName unique(@Nullable final String prefix)
	{
		final String prefixNorm = prefix != null ? prefix + "_" : "";
		final long uniqueMillis = lastUniqueMillis.updateAndGet(last -> Math.max(last + 1, System.currentTimeMillis()));
		final String name = prefixNorm + Instant.ofEpochMilli(uniqueMillis);
		return ofName(name);
	}
}
