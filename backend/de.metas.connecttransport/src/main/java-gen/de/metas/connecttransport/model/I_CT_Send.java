package de.metas.connecttransport.model;

import javax.annotation.Nullable;
import org.adempiere.model.ModelColumn;

/** Generated Interface for CT_Send
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_CT_Send 
{

	String Table_Name = "CT_Send";

//	/** AD_Table_ID=542662 */
//	int Table_ID = org.compiere.model.MTable.getTable_ID(Table_Name);


	/**
	 * Get Client.
	 * Client/Tenant for this installation.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getAD_Client_ID();

	String COLUMNNAME_AD_Client_ID = "AD_Client_ID";

	/**
	 * Set Organisation.
	 * Organisational entity within client
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setAD_Org_ID (int AD_Org_ID);

	/**
	 * Get Organisation.
	 * Organisational entity within client
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getAD_Org_ID();

	String COLUMNNAME_AD_Org_ID = "AD_Org_ID";

	/**
	 * Set Process Instance.
	 * Instance of a Process
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setAD_PInstance_ID (int AD_PInstance_ID);

	/**
	 * Get Process Instance.
	 * Instance of a Process
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getAD_PInstance_ID();

	ModelColumn<I_CT_Send, org.compiere.model.I_AD_PInstance> COLUMN_AD_PInstance_ID = new ModelColumn<>(I_CT_Send.class, "AD_PInstance_ID", org.compiere.model.I_AD_PInstance.class);
	String COLUMNNAME_AD_PInstance_ID = "AD_PInstance_ID";

	/**
	 * Get Created.
	 * Date this record was created
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCreated();

	ModelColumn<I_CT_Send, Object> COLUMN_Created = new ModelColumn<>(I_CT_Send.class, "Created", null);
	String COLUMNNAME_Created = "Created";

	/**
	 * Get Created By.
	 * User who created this records
	 *
	 * <br>Type: Table
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCreatedBy();

	String COLUMNNAME_CreatedBy = "CreatedBy";

	/**
	 * Set Exported at.
	 * When the export of the send was invoked;
 from then on it awaits the answer of Connect-Transport
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_ExportedAt (@Nullable java.sql.Timestamp CT_ExportedAt);

	/**
	 * Get Exported at.
	 * When the export of the send was invoked;
 from then on it awaits the answer of Connect-Transport
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_ExportedAt();

	ModelColumn<I_CT_Send, Object> COLUMN_CT_ExportedAt = new ModelColumn<>(I_CT_Send.class, "CT_ExportedAt", null);
	String COLUMNNAME_CT_ExportedAt = "CT_ExportedAt";

	/**
	 * Set File send.
	 * The Connect-Transport send whose export writes the upload file this send is part of.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_FileSend_ID (int CT_FileSend_ID);

	/**
	 * Get File send.
	 * The Connect-Transport send whose export writes the upload file this send is part of.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getCT_FileSend_ID();

	ModelColumn<I_CT_Send, de.metas.connecttransport.model.I_CT_Send> COLUMN_CT_FileSend_ID = new ModelColumn<>(I_CT_Send.class, "CT_FileSend_ID", de.metas.connecttransport.model.I_CT_Send.class);
	String COLUMNNAME_CT_FileSend_ID = "CT_FileSend_ID";

	/**
	 * Set CT run date.
	 * Date of the Connect-Transport run in which the stop was sent.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_RunDate (@Nullable java.sql.Timestamp CT_RunDate);

	/**
	 * Get CT run date.
	 * Date of the Connect-Transport run in which the stop was sent.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_RunDate();

	ModelColumn<I_CT_Send, Object> COLUMN_CT_RunDate = new ModelColumn<>(I_CT_Send.class, "CT_RunDate", null);
	String COLUMNNAME_CT_RunDate = "CT_RunDate";

	/**
	 * Set CT send.
	 * Send run to Connect-Transport for a tour instance.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_Send_ID (int CT_Send_ID);

	/**
	 * Get CT send.
	 * Send run to Connect-Transport for a tour instance.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_Send_ID();

	ModelColumn<I_CT_Send, Object> COLUMN_CT_Send_ID = new ModelColumn<>(I_CT_Send.class, "CT_Send_ID", null);
	String COLUMNNAME_CT_Send_ID = "CT_Send_ID";

	/**
	 * Set CT send status.
	 * Status of the send to Connect-Transport.
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_SendStatus (java.lang.String CT_SendStatus);

	/**
	 * Get CT send status.
	 * Status of the send to Connect-Transport.
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getCT_SendStatus();

	ModelColumn<I_CT_Send, Object> COLUMN_CT_SendStatus = new ModelColumn<>(I_CT_Send.class, "CT_SendStatus", null);
	String COLUMNNAME_CT_SendStatus = "CT_SendStatus";

	/**
	 * Set CT slot start.
	 * Start of the send slot this send belongs to.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_SlotStart (@Nullable java.sql.Timestamp CT_SlotStart);

	/**
	 * Get CT slot start.
	 * Start of the send slot this send belongs to.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_SlotStart();

	ModelColumn<I_CT_Send, Object> COLUMN_CT_SlotStart = new ModelColumn<>(I_CT_Send.class, "CT_SlotStart", null);
	String COLUMNNAME_CT_SlotStart = "CT_SlotStart";

	/**
	 * Set CT stop count.
	 * Number of stops sent with this send.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_StopCount (int CT_StopCount);

	/**
	 * Get CT stop count.
	 * Number of stops sent with this send.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getCT_StopCount();

	ModelColumn<I_CT_Send, Object> COLUMN_CT_StopCount = new ModelColumn<>(I_CT_Send.class, "CT_StopCount", null);
	String COLUMNNAME_CT_StopCount = "CT_StopCount";

	/**
	 * Set CT tour type.
	 * Tour type (night tour or day tour) in Connect-Transport.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_TourType (@Nullable java.lang.String CT_TourType);

	/**
	 * Get CT tour type.
	 * Tour type (night tour or day tour) in Connect-Transport.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_TourType();

	ModelColumn<I_CT_Send, Object> COLUMN_CT_TourType = new ModelColumn<>(I_CT_Send.class, "CT_TourType", null);
	String COLUMNNAME_CT_TourType = "CT_TourType";

	/**
	 * Set Delivery Date.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setDeliveryDate (@Nullable java.sql.Timestamp DeliveryDate);

	/**
	 * Get Delivery Date.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getDeliveryDate();

	ModelColumn<I_CT_Send, Object> COLUMN_DeliveryDate = new ModelColumn<>(I_CT_Send.class, "DeliveryDate", null);
	String COLUMNNAME_DeliveryDate = "DeliveryDate";

	/**
	 * Set Document No.
	 * Document sequence number of the document
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setDocumentNo (java.lang.String DocumentNo);

	/**
	 * Get Document No.
	 * Document sequence number of the document
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getDocumentNo();

	ModelColumn<I_CT_Send, Object> COLUMN_DocumentNo = new ModelColumn<>(I_CT_Send.class, "DocumentNo", null);
	String COLUMNNAME_DocumentNo = "DocumentNo";

	/**
	 * Set Error Message.
	 *
	 * <br>Type: Text
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setErrorMsg (@Nullable java.lang.String ErrorMsg);

	/**
	 * Get Error Message.
	 *
	 * <br>Type: Text
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getErrorMsg();

	ModelColumn<I_CT_Send, Object> COLUMN_ErrorMsg = new ModelColumn<>(I_CT_Send.class, "ErrorMsg", null);
	String COLUMNNAME_ErrorMsg = "ErrorMsg";

	/**
	 * Set Active.
	 * The record is active in the system
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsActive (boolean IsActive);

	/**
	 * Get Active.
	 * The record is active in the system
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isActive();

	ModelColumn<I_CT_Send, Object> COLUMN_IsActive = new ModelColumn<>(I_CT_Send.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Set CT final.
	 * The send is the final send of the tour instance.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsCT_Final (boolean IsCT_Final);

	/**
	 * Get CT final.
	 * The send is the final send of the tour instance.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isCT_Final();

	ModelColumn<I_CT_Send, Object> COLUMN_IsCT_Final = new ModelColumn<>(I_CT_Send.class, "IsCT_Final", null);
	String COLUMNNAME_IsCT_Final = "IsCT_Final";

	/**
	 * Set Tour Instance.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setM_Tour_Instance_ID (int M_Tour_Instance_ID);

	/**
	 * Get Tour Instance.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getM_Tour_Instance_ID();

	ModelColumn<I_CT_Send, Object> COLUMN_M_Tour_Instance_ID = new ModelColumn<>(I_CT_Send.class, "M_Tour_Instance_ID", null);
	String COLUMNNAME_M_Tour_Instance_ID = "M_Tour_Instance_ID";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_CT_Send, Object> COLUMN_Updated = new ModelColumn<>(I_CT_Send.class, "Updated", null);
	String COLUMNNAME_Updated = "Updated";

	/**
	 * Get Updated By.
	 * User who updated this records
	 *
	 * <br>Type: Table
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getUpdatedBy();

	String COLUMNNAME_UpdatedBy = "UpdatedBy";
}
