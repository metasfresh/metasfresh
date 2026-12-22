package de.metas.pos;

import de.metas.common.util.time.SystemTime;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Hands out the {@link POSOrder#getVersion()} values, which increase from save to save.
 * <p>
 * Kept in memory and based on the current time in millis: assumes that one app server loads and saves all POS orders, and that
 * the wall clock does not step back across a restart by more than the restart took.
 */
@Component
public class POSOrderVersionSource
{
	private final AtomicLong lastVersion = new AtomicLong(0);

	/**
	 * @return the version for a committed save: greater than any version returned so far
	 */
	public long next()
	{
		return lastVersion.updateAndGet(last -> Math.max(last + 1, SystemTime.millis()));
	}

	/**
	 * @return the version for an order loaded from DB, to be taken BEFORE reading it: not lower than any version returned so far,
	 * and lower than any version {@link #next()} returns later
	 */
	public long current()
	{
		return lastVersion.updateAndGet(last -> Math.max(last, SystemTime.millis()));
	}
}
