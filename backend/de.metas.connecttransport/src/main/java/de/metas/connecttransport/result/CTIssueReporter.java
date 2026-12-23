package de.metas.connecttransport.result;

import de.metas.error.IErrorManager;
import de.metas.error.IssueCreateRequest;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Writes Connect-Transport errors to {@code AD_Issue}. Never throws: it must not hide the error it reports. */
@Component
@Slf4j
public class CTIssueReporter
{
	private static final int ISSUE_SUMMARY_MAX_LENGTH = 2000;

	@NonNull private final IErrorManager errorManager = Services.get(IErrorManager.class);

	/** A feedback file or event that cannot be applied: logged, and written as {@code Connect-Transport <text>}. */
	public void report(@NonNull final Class<?> reportingClass, @NonNull final String text)
	{
		final String message = "Connect-Transport " + text;
		log.warn(message);
		createIssue(reportingClass, message);
	}

	/** Writes the message as it is, without logging it. */
	public void createIssue(@NonNull final Class<?> reportingClass, @NonNull final String message)
	{
		try
		{
			errorManager.createIssue(IssueCreateRequest.builder()
					.summary(StringUtils.trunc(message, ISSUE_SUMMARY_MAX_LENGTH))
					.loggerName(reportingClass.getName())
					.build());
		}
		catch (final Exception ex)
		{
			log.warn("Failed creating the AD_Issue for: {}", message, ex);
		}
	}
}
