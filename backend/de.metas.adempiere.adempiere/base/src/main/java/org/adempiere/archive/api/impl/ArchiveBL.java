package org.adempiere.archive.api.impl;

/*
 * #%L
 * de.metas.adempiere.adempiere.base
 * %%
 * Copyright (C) 2015 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.service.IBPartnerBL;
import de.metas.common.util.time.SystemTime;
import de.metas.i18n.Language;
import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.PInstanceId;
import de.metas.process.ProcessInfo;
import de.metas.report.DocumentReportFlavor;
import de.metas.user.UserId;
import de.metas.util.NumberUtils;
import de.metas.util.Services;
import de.metas.util.lang.SpringResourceUtils;
import lombok.NonNull;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.ad.persistence.ModelDynAttributeAccessor;
import org.adempiere.archive.AdArchive;
import org.adempiere.archive.ArchiveId;
import org.adempiere.archive.api.ArchiveRequest;
import org.adempiere.archive.api.ArchiveResult;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.archive.api.IArchiveDAO;
import org.adempiere.archive.api.IArchiveStorageFactory;
import org.adempiere.archive.spi.IArchiveStorage;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.model.PlainContextAware;
import org.adempiere.service.IClientDAO;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.IClientOrgAware;
import org.compiere.model.I_AD_Archive;
import org.compiere.model.I_AD_Client;
import org.compiere.model.I_AD_Process;
import org.compiere.model.X_AD_Client;
import org.compiere.util.Env;
import org.springframework.core.io.Resource;

import java.io.InputStream;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

public class ArchiveBL implements IArchiveBL
{
	private final IArchiveDAO archiveDAO = Services.get(IArchiveDAO.class);
	private final IArchiveStorageFactory archiveStorageFactory = Services.get(IArchiveStorageFactory.class);
	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	private final String SYSCONFIG_AttachDateAndTime = "de.metas.archive.AttachDateAndTime";

	/**
	 * Transient (non-persisted) flag telling the printing module to skip printing-queue-item creation for a given
	 * archive. Implementation detail behind {@link #setSuppressAutoPrint(I_AD_Archive, boolean)} /
	 * {@link #isSuppressAutoPrint(I_AD_Archive)} — do not access directly from outside this class.
	 */
	private static final ModelDynAttributeAccessor<I_AD_Archive, Boolean> SUPPRESS_AUTO_PRINT = new ModelDynAttributeAccessor<>(Boolean.class);

	@Override
	public @NonNull ArchiveResult archive(@NonNull final ArchiveRequest request)
	{
		if (request.isForce() || isToArchive(request))
		{
			return archive0(request);
		}
		else
		{
			return ArchiveResult.EMPTY;
		}

	}

	private ArchiveResult archive0(@NonNull final ArchiveRequest request)
	{
		// t.schoemeberg@metas.de, 03787: using the client/org of the archived PO, if possible
		final Properties ctxToUse = createContext(request);

		final IArchiveStorage storage = archiveStorageFactory.getArchiveStorage(ctxToUse);
		final I_AD_Archive archive = storage.newArchive(ctxToUse, request.getTrxName());
		archive.setDocumentFlavor(DocumentReportFlavor.toCode(request.getFlavor()));

		// FRESH-218: extract and set the language to the archive
		final String language = getLanguageFromReport(ctxToUse, request);
		archive.setAD_Language(language);
		archive.setDocumentNo(request.getDocumentNo());

		final boolean isAttachDateAndTimeEnabled = sysConfigBL.getBooleanValue(SYSCONFIG_AttachDateAndTime, false);

		if (isAttachDateAndTimeEnabled)
		{
			if (request.getArchiveName() != null && request.getArchiveName().contains(".pdf"))
			{
				final String fileName = request.getArchiveName();
				final int pdfIndex = fileName.lastIndexOf(".pdf");
				archive.setName(fileName.substring(0, pdfIndex) + " " + SystemTime.asTimestamp() + ".pdf");
			}
			else
			{
				archive.setName(request.getArchiveName() + " " + SystemTime.asTimestamp());
			}
		}
		else
		{
			archive.setName(request.getArchiveName());
		}

		archive.setC_Async_Batch_ID(NumberUtils.asInt(request.getAsyncBatchId(), -1));
		archive.setIsReport(request.isReport());
		//
		archive.setAD_Process_ID(AdProcessId.toRepoId(request.getProcessId()));

		final TableRecordReference recordRef = request.getRecordRef();
		archive.setAD_Table_ID(recordRef != null ? recordRef.getAD_Table_ID() : -1);
		archive.setRecord_ID(recordRef != null ? recordRef.getRecord_ID() : -1);

		archive.setC_BPartner_ID(BPartnerId.toRepoId(request.getBpartnerId()));
		archive.setPOReference(request.getPoReference());

		final byte[] byteArray = extractByteArray(request);
		storage.setBinaryData(archive, byteArray);

		//FRESH-349: Set ad_pinstance
		archive.setAD_PInstance_ID(PInstanceId.toRepoId(request.getPinstanceId()));

		// Printing:
		{
			archive.setIsDirectEnqueue(request.isDirectEnqueue());
			archive.setIsDirectProcessQueueItem(request.isDirectProcessQueueItem()); // create the print job or store PDF; not only enqueue to printing queue

			// NOTE: It doesn't make sense to persist this value, but it needs to be available in case the system has to create a printing queue item for this archive
			// (task https://github.com/metasfresh/metasfresh/issues/1240)
			COPIES_PER_ARCHIVE.setValue(archive, request.getCopies());
		}

		//
		// Save
		if (request.isSave())
		{
			InterfaceWrapperHelper.save(archive);
		}

		return ArchiveResult.builder()
				.archiveRecord(archive)
				.data(byteArray)
				.build();
	}

	private byte[] extractByteArray(@NonNull final ArchiveRequest request)
	{
		try
		{
			return SpringResourceUtils.toByteArray(request.getData());
		}
		catch (final RuntimeException e)
		{ // augment and rethrow
			throw AdempiereException.wrapIfNeeded(e)
					.appendParametersToMessage()
					.setParameter("request", request);
		}
	}

	/**
	 * Return the BPartner's language, in case the request has a jasper report set and this jasper report is a process that uses the BPartner language. If it was not found, fall back to the language set in the given context
	 * <p>
	 * Task <a href="https://metasfresh.atlassian.net/browse/FRESH-218">FRESH-218</a>
	 */
	private String getLanguageFromReport(
			@NonNull final Properties ctx,
			@NonNull final ArchiveRequest request)
	{
		if (request.getLanguage() != null)
		{
			return request.getLanguage().getAD_Language();
		}

		// the language from the given context. In case there will be no other language to fit the logic, this is the value to be returned.
		final String initialLanguage = Env.getAD_Language(ctx);

		final AdProcessId processId = request.getProcessId();
		final I_AD_Process process = processId != null
				? Services.get(IADProcessDAO.class).getById(processId)
				: null;

		// make sure there is a process set in the PrintInfo
		if (process == null)
		{
			return initialLanguage;
		}

		// in case the found process does not have the isUseBPartnerLanguage on true, there is no reason to search more
		final boolean isUseBPartnerLanguage = process.isUseBPartnerLanguage();
		if (!isUseBPartnerLanguage)
		{
			return initialLanguage;
		}

		final TableRecordReference recordRef = request.getRecordRef();
		if (recordRef == null)
		{
			return initialLanguage;
		}

		final Object record = recordRef.getModel(PlainContextAware.newWithTrxName(ctx, request.getTrxName()), Object.class);
		final IBPartnerBL bpartnerBL = Services.get(IBPartnerBL.class);
		return bpartnerBL.getLanguageForModel(record).map(Language::getAD_Language).orElse(initialLanguage);
	}

	private Properties createContext(
			@NonNull final ArchiveRequest request)
	{
		final TableRecordReference recordRef = request.getRecordRef();
		if (recordRef == null)
		{
			return request.getCtx();
		}

		final IClientOrgAware record = recordRef.getModel(
				PlainContextAware.newWithTrxName(request.getCtx(), request.getTrxName()),
				IClientOrgAware.class);
		if (record == null)
		{
			// attached record was not found. return the initial context (an error was already logged by loader)
			return request.getCtx();
		}
		final Properties ctxToUse = Env.deriveCtx(request.getCtx());
		Env.setContext(ctxToUse, Env.CTXNAME_AD_Client_ID, record.getAD_Client_ID());
		Env.setContext(ctxToUse, Env.CTXNAME_AD_Org_ID, record.getAD_Org_ID());
		// setClientOrg(archivedPO);

		return ctxToUse;

	}

	private boolean isToArchive(
			@NonNull final ArchiveRequest request)
	{
		final String autoArchive = getAutoArchiveType(request.getCtx());

		// Nothing to Archive
		if (autoArchive.equals(X_AD_Client.AUTOARCHIVE_None))
		{
			return false;
		}
		// Archive External only
		if (autoArchive.equals(X_AD_Client.AUTOARCHIVE_ExternalDocuments))
		{
			if (request.isReport())
			{
				return false;
			}
		}
		// Archive Documents only
		if (autoArchive.equals(X_AD_Client.AUTOARCHIVE_Documents))
		{
			return !request.isReport();
		}
		return true;
	}

	public boolean isToArchive(final Properties ctx, final ProcessInfo processInfo)
	{
		final String autoArchive = getAutoArchiveType(ctx);

		// Nothing to Archive
		if (autoArchive.equals(X_AD_Client.AUTOARCHIVE_None))
		{
			return false;
		}
		// Archive External only
		if (autoArchive.equals(X_AD_Client.AUTOARCHIVE_ExternalDocuments))
		{
			if (processInfo.isReportingProcess())
			{
				return false;
			}
		}
		// Archive Documents only
		if (autoArchive.equals(X_AD_Client.AUTOARCHIVE_Documents))
		{
			if (processInfo.isReportingProcess())
			{
				return false;
			}
		}
		return true;
	}

	private static String getAutoArchiveType(final Properties ctx)
	{
		final I_AD_Client client = Services.get(IClientDAO.class).retriveClient(ctx, Env.getAD_Client_ID(ctx));
		final String aaClient = client.getAutoArchive();
		final String aaRole = null; // role.getAutoArchive(); // TODO
		String aa = aaClient;
		if (aa == null)
		{
			aa = X_AD_Client.AUTOARCHIVE_None;
		}
		if (aaRole != null)
		{
			if (aaRole.equals(X_AD_Client.AUTOARCHIVE_AllReportsDocuments))
			{
				aa = aaRole;
			}
			else if (aaRole.equals(X_AD_Client.AUTOARCHIVE_Documents)
					&& !aaClient
					.equals(X_AD_Client.AUTOARCHIVE_AllReportsDocuments))
			{
				aa = aaRole;
			}
		}
		return aa;
	}

	@Override
	public String getContentType(final I_AD_Archive archive)
	{
		// NOTE: at this moment we are storing only PDFs
		return "application/pdf";
	}

	@Override
	public byte[] getBinaryData(final I_AD_Archive archive)
	{
		return archiveStorageFactory.getArchiveStorage(archive).getBinaryData(archive);
	}

	@Override
	public void setBinaryData(final I_AD_Archive archive, final byte[] data)
	{
		archiveStorageFactory.getArchiveStorage(archive).setBinaryData(archive, data);
	}

	@Override
	public InputStream getBinaryDataAsStream(final I_AD_Archive archive)
	{
		return archiveStorageFactory.getArchiveStorage(archive).getBinaryDataAsStream(archive);
	}

	@Override
	public Optional<AdArchive> getLastArchive(
			@NonNull final TableRecordReference reference)
	{
		return getLastArchiveRecord(reference).map(this::toAdArchive);
	}

	@Override
	public Optional<I_AD_Archive> getLastArchiveRecord(
			@NonNull final TableRecordReference reference)
	{
		final IArchiveDAO archiveDAO = Services.get(IArchiveDAO.class);
		final List<I_AD_Archive> lastArchives = archiveDAO.retrieveLastArchives(Env.getCtx(), reference, QueryLimit.ONE);

		if (lastArchives.isEmpty())
		{
			return Optional.empty();
		}
		else
		{
			return Optional.of(lastArchives.get(0));
		}
	}

	@Override
	public Optional<Resource> getLastArchiveBinaryData(
			@NonNull final TableRecordReference reference)
	{
		return getLastArchive(reference).map(AdArchive::getArchiveDataAsResource);
	}

	@Override
	public ImmutableMap<TableRecordReference, I_AD_Archive> getLastArchiveRecordsByRecordRef(@NonNull final Collection<TableRecordReference> recordRefs)
	{
		return archiveDAO.retrieveLastArchivesByRecordRef(recordRefs);
	}

	@Override
	public Optional<I_AD_Archive> getArchiveRecordById(@NonNull final ArchiveId archiveId)
	{
		return Optional.ofNullable(archiveDAO.retrieveArchive(archiveId));
	}

	@Override
	public ImmutableMap<ArchiveId, I_AD_Archive> getArchiveRecordsByIds(@NonNull final Collection<ArchiveId> archiveIds)
	{
		return archiveDAO.retrieveArchivesByIds(archiveIds);
	}

	@Override
	public void updatePrintedRecords(final ImmutableSet<ArchiveId> ids, final UserId userId)
	{
		archiveDAO.updatePrintedRecords(ids, userId);
	}

	@Override
	public void setSuppressAutoPrint(final I_AD_Archive archive, final boolean suppressAutoPrint)
	{
		SUPPRESS_AUTO_PRINT.setValue(archive, suppressAutoPrint);
	}

	@Override
	public boolean isSuppressAutoPrint(final I_AD_Archive archive)
	{
		return SUPPRESS_AUTO_PRINT.getValue(archive, false);
	}

	private AdArchive toAdArchive(final I_AD_Archive record)
	{
		return AdArchive.builder()
				.id(ArchiveId.ofRepoId(record.getAD_Archive_ID()))
				.archiveData(getBinaryData(record))
				.contentType(getContentType(record))
				.build();
	}
}
