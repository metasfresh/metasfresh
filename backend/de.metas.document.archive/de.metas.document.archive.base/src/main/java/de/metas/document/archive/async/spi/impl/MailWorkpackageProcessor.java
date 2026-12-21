package de.metas.document.archive.async.spi.impl;

import com.google.common.annotations.VisibleForTesting;
import de.metas.async.api.IQueueDAO;
import de.metas.async.exceptions.WorkpackageSkipRequestException;
import de.metas.async.model.I_C_Queue_WorkPackage;
import de.metas.async.spi.IWorkpackageProcessor;
import de.metas.attachments.AttachmentEntryService;
import de.metas.bpartner.service.IBPartnerBL;
import de.metas.common.util.time.SystemTime;
import de.metas.document.DocBaseAndSubType;
import de.metas.document.DocTypeId;
import de.metas.document.IDocTypeDAO;
import de.metas.document.archive.api.ArchiveFileNameService;
import de.metas.document.archive.mailrecipient.DocOutBoundRecipient;
import de.metas.document.archive.mailrecipient.DocOutBoundRecipientId;
import de.metas.document.archive.mailrecipient.DocOutBoundRecipientService;
import de.metas.document.archive.mailrecipient.DocOutboundLogRecipientRecheckService;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log_Line;
import de.metas.document.archive.notification.delay.DocOutboundNotificationDelayService;
import de.metas.email.EMailAddress;
import de.metas.email.EMailAttachment;
import de.metas.email.EMailRequest;
import de.metas.email.EMailSentStatus;
import de.metas.email.MailService;
import de.metas.email.mailboxes.Mailbox;
import de.metas.email.mailboxes.MailboxQuery;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.Language;
import de.metas.letter.BoilerPlate;
import de.metas.letter.BoilerPlateId;
import de.metas.letter.BoilerPlateRepository;
import de.metas.logging.LogManager;
import de.metas.organization.ClientAndOrgId;
import de.metas.organization.OrgId;
import de.metas.process.AdProcessId;
import de.metas.process.ProcessExecutor;
import de.metas.util.Check;
import de.metas.util.Loggables;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.ad.expression.api.IExpressionEvaluator;
import org.adempiere.ad.expression.api.IStringExpression;
import org.adempiere.ad.expression.api.impl.StringExpressionCompiler;
import org.adempiere.ad.persistence.TableModelLoader;
import org.adempiere.archive.api.ArchiveEmailSentStatus;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.archive.api.IArchiveEventManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_Archive;
import org.compiere.model.I_AD_PInstance;
import org.compiere.model.I_C_DocType;
import org.compiere.util.Env;
import org.compiere.util.Evaluatee;
import org.compiere.util.Evaluatees;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

import static de.metas.attachments.AttachmentTags.TAGNAME_SEND_VIA_EMAIL;

/**
 * Async processor that sends the PDFs of {@link I_C_Doc_Outbound_Log_Line}s' {@link I_AD_Archive}s as Email.
 * The recipient's email address is taken from {@link I_C_Doc_Outbound_Log#getCurrentEMailAddress()}.
 * Right before sending, the recipients are re-checked against active data; where no usable address remains, no mail is sent.
 *
 * @author metas-dev <dev@metasfresh.com>
 */
public class MailWorkpackageProcessor implements IWorkpackageProcessor
{
	//
	// Services
	private static final Logger logger = LogManager.getLogger(MailWorkpackageProcessor.class);
	private final transient IQueueDAO queueDAO = Services.get(IQueueDAO.class);
	private final transient IMsgBL msgBL = Services.get(IMsgBL.class);
	private final transient IArchiveEventManager archiveEventManager = Services.get(IArchiveEventManager.class);
	private final transient IArchiveBL archiveBL = Services.get(IArchiveBL.class);
	private final transient IDocTypeDAO docTypeDAO = Services.get(IDocTypeDAO.class);

	private final transient ArchiveFileNameService archiveFileNameService = SpringContextHolder.instance.getBean(ArchiveFileNameService.class);
	private final transient MailService mailService = SpringContextHolder.instance.getBean(MailService.class);
	private final transient BoilerPlateRepository boilerPlateRepository = SpringContextHolder.instance.getBean(BoilerPlateRepository.class);
	private final transient DocOutBoundRecipientService docOutBoundRecipientService = SpringContextHolder.instance.getBean(DocOutBoundRecipientService.class);
	private final transient AttachmentEntryService attachmentEntryService = SpringContextHolder.instance.getBean(AttachmentEntryService.class);
	private final transient DocOutboundNotificationDelayService notificationDelayService = SpringContextHolder.instance.getBean(DocOutboundNotificationDelayService.class);
	private final transient DocOutboundLogRecipientRecheckService recipientRecheckService = SpringContextHolder.instance.getBean(DocOutboundLogRecipientRecheckService.class);
	private final transient ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	private static final int DEFAULT_SkipTimeoutOnConnectionError = 1000 * 60 * 5; // 5min
	/** Max time (ms) to hold a mail notification waiting for readiness (e.g. carrier tracking URL); 0 = never delay. Replaces the former hardcoded 60s cap + boolean switch. */
	private static final String SYSCONFIG_MailNotificationMaxDelayMillis = "mailNotificationMaxDelayMillis";
	private static final int NOTIFICATION_DELAY_RETRY_MILLIS = 2 * 1000;

	private static final AdMessageKey MSG_EmailSubject = AdMessageKey.of("MailWorkpackageProcessor.EmailSubject");
	private static final AdMessageKey MSG_EmailMessage = AdMessageKey.of("MailWorkpackageProcessor.EmailMessage");

	@Override
	public Result processWorkPackage(final @NonNull I_C_Queue_WorkPackage workpackage, final String localTrxName)
	{
		final List<I_C_Doc_Outbound_Log_Line> logLines = queueDAO.retrieveAllItems(workpackage, I_C_Doc_Outbound_Log_Line.class);
		final ClientAndOrgId clientAndOrgId = ClientAndOrgId.ofClientAndOrg(workpackage.getAD_Client_ID(), workpackage.getAD_Org_ID());
		final int maxDelayMillis = sysConfigBL.getIntValue(SYSCONFIG_MailNotificationMaxDelayMillis, 0, clientAndOrgId);
		assertNotificationReadyOrSkip(notificationDelayService, workpackage, logLines, maxDelayMillis);
		for (final I_C_Doc_Outbound_Log_Line logLine : logLines)
		{
			final I_AD_Archive archive = logLine.getAD_Archive();
			Check.assumeNotNull(archive, "archive not null for C_Doc_Outbound_Log_Line={}", logLine);

			final I_C_Doc_Outbound_Log docOutboundLogRecord = logLine.getC_Doc_Outbound_Log();
			if (!isSendable(docOutboundLogRecord))
			{
				// the recipients might have been deactivated or changed since the WP's enqueuing
				Loggables.get()
						.addLog("Skip C_Doc_Outbound_Log_Line_ID={}: no recipient from active data; C_Doc_Outbound_Log={}",
								logLine.getC_Doc_Outbound_Log_Line_ID(), docOutboundLogRecord);
				continue;
			}

			sendEMail(docOutboundLogRecord, archive, workpackage.getAD_PInstance());
		}

		return Result.SUCCESS;
	}

	@VisibleForTesting
	boolean isSendable(@NonNull final I_C_Doc_Outbound_Log log)
	{
		return recipientRecheckService.prepareForSending(log);
	}

	@VisibleForTesting
	static void assertNotificationReadyOrSkip(
			@NonNull final DocOutboundNotificationDelayService notificationDelayService,
			@NonNull final I_C_Queue_WorkPackage workpackage,
			@NonNull final List<I_C_Doc_Outbound_Log_Line> logLines,
			final int maxDelayMillis)
	{
		if (maxDelayMillis <= 0)
		{
			return; // feature off (SysConfig mailNotificationMaxDelayMillis=0): never delay
		}

		final boolean anyNeedsDelay = logLines.stream()
				.map(I_C_Doc_Outbound_Log_Line::getC_Doc_Outbound_Log)
				.anyMatch(notificationDelayService::shouldDelaySending);
		if (!anyNeedsDelay)
		{
			return;
		}

		final long elapsedMillis = SystemTime.millis() - workpackage.getCreated().getTime();
		if (elapsedMillis >= maxDelayMillis)
		{
			Loggables.get().addLog("Notification max delay ({}ms) reached for C_Queue_WorkPackage_ID={}; sending anyway",
					maxDelayMillis, workpackage.getC_Queue_WorkPackage_ID());
			return;
		}

		throw WorkpackageSkipRequestException.createWithTimeout(
				"Waiting for shipment tracking URL(s) before sending notification", NOTIFICATION_DELAY_RETRY_MILLIS);
	}

	private void sendEMail(
			@NonNull final I_C_Doc_Outbound_Log docOutboundLogRecord,
			@NonNull final I_AD_Archive archive,
			@Nullable final I_AD_PInstance pInstance)
	{
		try
		{
			sendEMail0(docOutboundLogRecord, archive, pInstance);
		}
		catch (final Exception e)
		{
			if (EMailSentStatus.isConnectionError(e))
			{
				throw WorkpackageSkipRequestException.createWithTimeoutAndThrowable(e.getLocalizedMessage(), DEFAULT_SkipTimeoutOnConnectionError, e);
			}
			else
			{
				//noinspection DataFlowIssue
				throw AdempiereException.wrapIfNeeded(e);
			}
		}
	}

	private void sendEMail0(
			@NonNull final I_C_Doc_Outbound_Log docOutboundLogRecord,
			@NonNull final I_AD_Archive archive,
			@Nullable final I_AD_PInstance pInstance)
	{
		final Properties ctx = InterfaceWrapperHelper.getCtx(archive);

		// task FRESH-218
		// set the archive language in the mailing context. This ensures us that the mail will be sent in this language.
		final String archiveLanguage = archive.getAD_Language();
		if (archiveLanguage != null)
		{
			ctx.setProperty(Env.CTXNAME_AD_Language, archiveLanguage);
		}

		final Mailbox mailbox = mailService.findMailbox(MailboxQuery.builder()
				.clientId(ClientId.ofRepoId(docOutboundLogRecord.getAD_Client_ID()))
				.orgId(OrgId.ofRepoId(docOutboundLogRecord.getAD_Org_ID()))
				.adProcessId(pInstance != null ? AdProcessId.ofRepoIdOrNull(pInstance.getAD_Process_ID()) : ProcessExecutor.getCurrentProcessIdOrNull())
				.docBaseAndSubType(extractDocBaseAndSubType(docOutboundLogRecord))
				.build());

		// note that we verified this earlier
		final EMailAddress mailTo = EMailAddress.optionalOfNullable(docOutboundLogRecord.getCurrentEMailAddress())
				.orElseThrow(() -> new AdempiereException("C_Doc_Outbound_Log needs to have a non-empty CurrentEMailAddress value; C_Doc_Outbound_Log=" + docOutboundLogRecord));


		final EMailAddress mailCc = EMailAddress.ofNullableString(docOutboundLogRecord.getCurrentEMailAddressCC());

		// Create and send email
		final ArchiveEmailSentStatus status;
		{
			final ArrayList<EMailAttachment> emailAttachments = extractAttachments(docOutboundLogRecord, archive);
			if (emailAttachments.isEmpty())
			{
				status = ArchiveEmailSentStatus.Failure;
				Loggables.addLog("No documents to attach on email for C_Doc_Outbound_Log_ID={}; -> not sending mail", docOutboundLogRecord.getC_Doc_Outbound_Log_ID());
			}
			else
			{
				final EmailParams emailParams = extractEmailParams(docOutboundLogRecord);
				mailService.sendEMail(EMailRequest.builder()
						.mailbox(mailbox)
						.to(mailTo)
						.cc(mailCc)
						.subject(emailParams.getSubject())
						.message(emailParams.getMessage())
						.html(emailParams.isHtml())
						.attachments(emailAttachments)
						.build());

				status = ArchiveEmailSentStatus.Success;
			}
		}

		//
		// Create doc outbound log entry
		{

			archiveEventManager.fireEmailSent(
					archive,
					null,
					mailbox.getEmail(),
					mailTo,
					mailCc,
					null,
					status);
		}
	}

	private ArrayList<EMailAttachment> extractAttachments(@NonNull final I_C_Doc_Outbound_Log docOutboundLogRecord, @NonNull final I_AD_Archive archive)
	{
		final TableRecordReference recordRef = TableRecordReference.ofReferenced(docOutboundLogRecord);
		final ArrayList<EMailAttachment> result = attachmentEntryService.streamEmailAttachments(recordRef, TAGNAME_SEND_VIA_EMAIL)
				.map(MailWorkpackageProcessor::toEmailAttachment)
				.collect(Collectors.toCollection(ArrayList::new));

		final byte[] archiveData = archiveBL.getBinaryData(archive);
		if (archiveData != null && archiveData.length > 0)
		{
			final String pdfFileName = archiveFileNameService.computePdfFileName(docOutboundLogRecord);
			final EMailAttachment attachment = EMailAttachment.ofNullable(pdfFileName, archiveData);
			if (attachment != null)
			{
				result.add(attachment);
			}
		}

		return result;
	}

	private static EMailAttachment toEmailAttachment(@NonNull final de.metas.attachments.EmailAttachment attachment)
	{
		final String filename = attachment.getFilename();
		final EMailAttachment emailAttachment = EMailAttachment.ofNullable(filename, attachment.getAttachmentDataSupplier().get());
		if (emailAttachment == null)
		{
			logger.warn("Skip adding byte attachment because the content is empty for {}", filename);
			return null;
		}
		return emailAttachment;
	}

	@Nullable
	private DocBaseAndSubType extractDocBaseAndSubType(final I_C_Doc_Outbound_Log docOutboundLogRecord)
	{
		final DocTypeId docTypeId = DocTypeId.ofRepoIdOrNull(docOutboundLogRecord.getC_DocType_ID());
		if (docTypeId == null)
		{
			return null;
		}

		final I_C_DocType docType = Services.get(IDocTypeDAO.class).getById(docTypeId);
		return DocBaseAndSubType.of(docType.getDocBaseType(), docType.getDocSubType());
	}

	private EmailParams extractEmailParams(@NonNull final I_C_Doc_Outbound_Log docOutboundLogRecord)
	{
		final Language language = extractLanguage(docOutboundLogRecord);
		final Evaluatee evalCtx = createEvaluationContext(docOutboundLogRecord);

		if (docOutboundLogRecord.getC_DocType_ID() > 0)
		{
			final I_C_DocType docTypeRecord = docTypeDAO.getById(docOutboundLogRecord.getC_DocType_ID());
			if (docTypeRecord.getAD_BoilerPlate_ID() > 0)
			{
				final BoilerPlateId boilerPlateId = BoilerPlateId.ofRepoId(docTypeRecord.getAD_BoilerPlate_ID());
				final BoilerPlate boilerPlate = boilerPlateRepository.getByBoilerPlateId(boilerPlateId, language);

				Loggables.addLog("createEmailParams - Using the boilerPlate with boilerPlateId={} of the C_Doc_Outbound_Log's C_DocType", boilerPlateId);

				return EmailParams
						.builder()
						.subject(boilerPlate.evaluateSubject(evalCtx))
						.message(boilerPlate.evaluateTextSnippet(evalCtx))
						.build();
			}
		}

		Loggables.addLog("createEmailParams - AD_Messages with values {} and {}", MSG_EmailSubject, MSG_EmailMessage);

		final IStringExpression subject = StringExpressionCompiler.instance.compile(msgBL.getMsg(language.getAD_Language(), MSG_EmailSubject));
		final IStringExpression message = StringExpressionCompiler.instance.compile(msgBL.getMsg(language.getAD_Language(), MSG_EmailMessage));

		return EmailParams
				.builder()
				.subject(subject.evaluate(evalCtx, IExpressionEvaluator.OnVariableNotFound.Preserve))
				.message(message.evaluate(evalCtx, IExpressionEvaluator.OnVariableNotFound.Preserve))
				.build();
	}

	private Language extractLanguage(@NonNull final I_C_Doc_Outbound_Log docOutboundLogRecord)
	{
		DocOutBoundRecipient recipient = null;
		if (docOutboundLogRecord.getCurrentEMailRecipient_ID() > 0)
		{
			recipient = docOutBoundRecipientService.getById(DocOutBoundRecipientId.ofRepoId(docOutboundLogRecord.getCurrentEMailRecipient_ID()));
			final Language userLanguage = recipient.getUserLanguage();
			if (userLanguage != null)
			{
				Loggables.addLog(
						"extractLanguage - Using the userLanguage={} of the C_Doc_Outbound_Log's CurrentEMailRecipient_ID={}",
						userLanguage.getAD_Language(), docOutboundLogRecord.getCurrentEMailRecipient_ID());
				return userLanguage;

			}
		}

		if (docOutboundLogRecord.getC_BPartner_ID() > 0)
		{
			final Language bPartnerLanguage = Services.get(IBPartnerBL.class).getLanguageForModel(docOutboundLogRecord).orElse(null);
			if (bPartnerLanguage != null)
			{
				Loggables.addLog(
						"extractLanguage - Using language={} of the C_Doc_Outbound_Log'sC_BPartner_ID={}",
						bPartnerLanguage.getAD_Language(), docOutboundLogRecord.getC_BPartner_ID());
				return bPartnerLanguage;
			}
		}

		if (recipient != null && recipient.getBPartnerLanguage() != null)
		{
			final Language bPartnerLanguage = recipient.getBPartnerLanguage();
			Loggables.addLog(
					"extractLanguage - Using the bPartnerLanguage={} of the C_Doc_Outbound_Log's CurrentEMailRecipient_ID={}",
					bPartnerLanguage.getAD_Language(), docOutboundLogRecord.getCurrentEMailRecipient_ID());
			return bPartnerLanguage;
		}

		final Language language = Language.getLanguage(Env.getADLanguageOrBaseLanguage());
		Loggables.addLog("extractLanguage - Using the language={} returned by Env.getADLanguageOrBaseLanguage()", language);
		return language;
	}

	private Evaluatee createEvaluationContext(@NonNull final I_C_Doc_Outbound_Log docOutboundLogRecord)
	{
		final TableRecordReference modelRef = TableRecordReference.ofOrNull(docOutboundLogRecord.getAD_Table_ID(), docOutboundLogRecord.getRecord_ID());
		final Evaluatee modelCtx = modelRef != null
				? TableModelLoader.instance.getPO(modelRef)
				: Evaluatees.empty();

		return modelCtx
				.andComposeWith(InterfaceWrapperHelper.getEvaluatee(docOutboundLogRecord));
	}

	@Value
	@Builder
	private static class EmailParams
	{
		String subject;
		String message;

		private boolean isHtml()
		{
			if (Check.isEmpty(message))
			{
				// no message => no html
				return false;
			}

			return message.toLowerCase().contains("<html>");
		}
	}
}
