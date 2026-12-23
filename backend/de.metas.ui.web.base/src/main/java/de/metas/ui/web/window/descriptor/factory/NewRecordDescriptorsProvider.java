package de.metas.ui.web.window.descriptor.factory;

import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.quick_input.service.BPartnerQuickInputService;
import de.metas.document.NewRecordContext;
import de.metas.logging.LogManager;
import de.metas.ui.web.window.datatypes.WindowId;
import de.metas.ui.web.window.descriptor.DocumentEntityDescriptor;
import de.metas.ui.web.window.descriptor.NewRecordDescriptor;
import de.metas.ui.web.window.descriptor.NewRecordDescriptor.ProcessNewRecordDocumentRequest;
import lombok.NonNull;
import org.adempiere.ad.element.api.AdWindowId;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_QuickInput;
import org.slf4j.Logger;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.util.concurrent.ConcurrentHashMap;

/*
 * #%L
 * metasfresh-webui-api
 * %%
 * Copyright (C) 2017 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

/**
 * Provides {@link NewRecordDescriptor}s.
 *
 * @implSpec <a href="https://github.com/metasfresh/metasfresh/issues/1090">task</a>
 */
@Component
public class NewRecordDescriptorsProvider
{
	// services
	@NonNull private static final Logger logger = LogManager.getLogger(NewRecordDescriptorsProvider.class);
	@NonNull private final DocumentDescriptorFactory documentDescriptors;
	@NonNull private final BPartnerQuickInputService bpartnerQuickInputService;

	private final ConcurrentHashMap<String, NewRecordDescriptor> newRecordDescriptorsByTableName = new ConcurrentHashMap<>();

	NewRecordDescriptorsProvider(
			@NonNull final DocumentDescriptorFactory documentDescriptors,
			@NonNull final BPartnerQuickInputService bpartnerQuickInputService)
	{
		this.documentDescriptors = documentDescriptors;
		this.bpartnerQuickInputService = bpartnerQuickInputService;
	}

	/**
	 * Registers the built-in {@link I_C_BPartner} new-record descriptor.
	 * <p>
	 * Deferred to {@link ApplicationReadyEvent} on purpose: resolving the window id reaches {@code SpringContextHolder},
	 * which {@code StartupListener} only configures on {@code ContextRefreshedEvent}. Doing this in the {@code @Component}
	 * constructor makes webapi boot depend on bean-instantiation order and can fail with
	 * {@code AdempiereException: SpringApplicationContext not configured yet}. {@code ApplicationReadyEvent} fires strictly
	 * after all {@code ContextRefreshedEvent} processing, so the holder is guaranteed configured. The registry is only read
	 * at runtime (on a user "new record quick input"), well after this, so deferring the registration changes nothing but
	 * its timing.
	 */
	@EventListener(ApplicationReadyEvent.class)
	public void registerBuiltInDescriptors()
	{
		final AdWindowId bpartnerQuickInputAdWindowId = bpartnerQuickInputService.getNewBPartnerWindowId().orElse(null);
		if (bpartnerQuickInputAdWindowId != null)
		{
			addNewRecordDescriptor(NewRecordDescriptor.of(
					I_C_BPartner.Table_Name,
					WindowId.of(bpartnerQuickInputAdWindowId),
					this::handleNewBPartnerRequest));
		}
		else
		{
			logger.warn("No window found for " + I_C_BPartner_QuickInput.Table_Name);
		}
	}

	private int handleNewBPartnerRequest(final ProcessNewRecordDocumentRequest request)
	{
		final I_C_BPartner_QuickInput template = InterfaceWrapperHelper.getPO(request.getDocument());
		final BPartnerId bpartnerId = bpartnerQuickInputService.createBPartnerFromTemplate(
				template,
				NewRecordContext.builder()
						.loginOrgId(request.getLoginOrgId())
						.loggedUserId(request.getLoggedUserId())
						.loginLanguage(request.getLoginLanguage())
						.build()
		);

		return bpartnerId.getRepoId();
	}

	public void addNewRecordDescriptor(@NonNull final NewRecordDescriptor newRecordDescriptor)
	{
		newRecordDescriptorsByTableName.put(newRecordDescriptor.getTableName(), newRecordDescriptor);
		logger.info("Registered {}", newRecordDescriptor);
	}

	public NewRecordDescriptor getNewRecordDescriptorOrNull(@NonNull final String tableName)
	{
		return newRecordDescriptorsByTableName.get(tableName);
	}

	/**
	 * @param entityDescriptor the entity descriptor of the quick input window (e.g. for BPartner that is C_BPartner_QuickInput)
	 * @return new record descriptor
	 */
	public NewRecordDescriptor getNewRecordDescriptor(final DocumentEntityDescriptor entityDescriptor)
	{
		final WindowId newRecordWindowId = entityDescriptor.getWindowId();

		return newRecordDescriptorsByTableName.values()
				.stream()
				.filter(descriptor -> WindowId.equals(newRecordWindowId, descriptor.getNewRecordWindowId()))
				.findFirst()
				.orElseThrow(() -> new AdempiereException("No new record quick input defined windowId=" + newRecordWindowId));
	}

	@Nullable
	public DocumentEntityDescriptor getNewRecordEntityDescriptorIfAvailable(@NonNull final String tableName)
	{
		final NewRecordDescriptor newRecordDescriptor = getNewRecordDescriptorOrNull(tableName);
		if (newRecordDescriptor == null)
		{
			return null;
		}

		try
		{
			return documentDescriptors.getDocumentEntityDescriptor(newRecordDescriptor.getNewRecordWindowId());
		}
		catch (final Exception ex)
		{
			logger.warn("Failed fetching document entity descriptor for {}. Ignored", newRecordDescriptor, ex);
			return null;
		}
	}
}
