package org.compiere.model;

import java.math.BigDecimal;
import javax.annotation.Nullable;
import org.adempiere.model.ModelColumn;

/** Generated Interface for M_Delivery_Planning
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_M_Delivery_Planning 
{

	String Table_Name = "M_Delivery_Planning";

//	/** AD_Table_ID=542259 */
//	int Table_ID = org.compiere.model.MTable.getTable_ID(Table_Name);


	/**
	 * Set Actual Discharge Quantity.
	 * The quantity actually discharged.
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setActualDischargeQuantity (BigDecimal ActualDischargeQuantity);

	/**
	 * Get Actual Discharge Quantity.
	 * The quantity actually discharged.
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getActualDischargeQuantity();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_ActualDischargeQuantity = new ModelColumn<>(I_M_Delivery_Planning.class, "ActualDischargeQuantity", null);
	String COLUMNNAME_ActualDischargeQuantity = "ActualDischargeQuantity";

	/**
	 * Set Actual Load Quantity.
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setActualLoadQty (BigDecimal ActualLoadQty);

	/**
	 * Get Actual Load Quantity.
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getActualLoadQty();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_ActualLoadQty = new ModelColumn<>(I_M_Delivery_Planning.class, "ActualLoadQty", null);
	String COLUMNNAME_ActualLoadQty = "ActualLoadQty";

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
	 * Set ATA.
	 * Actual Arrival Date
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setATA (@Nullable java.sql.Timestamp ATA);

	/**
	 * Get ATA.
	 * Actual Arrival Date
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getATA();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_ATA = new ModelColumn<>(I_M_Delivery_Planning.class, "ATA", null);
	String COLUMNNAME_ATA = "ATA";

	/**
	 * Set ATD.
	 * Actual Shipping Date
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setATD (@Nullable java.sql.Timestamp ATD);

	/**
	 * Get ATD.
	 * Actual Shipping Date
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getATD();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_ATD = new ModelColumn<>(I_M_Delivery_Planning.class, "ATD", null);
	String COLUMNNAME_ATD = "ATD";

	/**
	 * Set Batch.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setBatch (@Nullable java.lang.String Batch);

	/**
	 * Get Batch.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getBatch();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_Batch = new ModelColumn<>(I_M_Delivery_Planning.class, "Batch", null);
	String COLUMNNAME_Batch = "Batch";

	/**
	 * Set Partner Name.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setBPartnerName (@Nullable java.lang.String BPartnerName);

	/**
	 * Get Partner Name.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a lazy loading column and it might affect the performances
	 */
	@Deprecated
	@Nullable java.lang.String getBPartnerName();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_BPartnerName = new ModelColumn<>(I_M_Delivery_Planning.class, "BPartnerName", null);
	String COLUMNNAME_BPartnerName = "BPartnerName";

	/**
	 * Set Business Partner.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setC_BPartner_ID (int C_BPartner_ID);

	/**
	 * Get Business Partner.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getC_BPartner_ID();

	String COLUMNNAME_C_BPartner_ID = "C_BPartner_ID";

	/**
	 * Set Location.
	 * Identifies the address of the business partner
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setC_BPartner_Location_ID (int C_BPartner_Location_ID);

	/**
	 * Get Location.
	 * Identifies the address of the business partner
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getC_BPartner_Location_ID();

	String COLUMNNAME_C_BPartner_Location_ID = "C_BPartner_Location_ID";

	/**
	 * Set Destination Country.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setC_DestinationCountry_ID (int C_DestinationCountry_ID);

	/**
	 * Get Destination Country.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getC_DestinationCountry_ID();

	ModelColumn<I_M_Delivery_Planning, org.compiere.model.I_C_Country> COLUMN_C_DestinationCountry_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "C_DestinationCountry_ID", org.compiere.model.I_C_Country.class);
	String COLUMNNAME_C_DestinationCountry_ID = "C_DestinationCountry_ID";

	/**
	 * Set Incoterms.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setC_Incoterms_ID (int C_Incoterms_ID);

	/**
	 * Get Incoterms.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getC_Incoterms_ID();

	ModelColumn<I_M_Delivery_Planning, org.compiere.model.I_C_Incoterms> COLUMN_C_Incoterms_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "C_Incoterms_ID", org.compiere.model.I_C_Incoterms.class);
	String COLUMNNAME_C_Incoterms_ID = "C_Incoterms_ID";

	/**
	 * Set Sales order.
	 * Order
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setC_Order_ID (int C_Order_ID);

	/**
	 * Get Sales order.
	 * Order
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getC_Order_ID();

	ModelColumn<I_M_Delivery_Planning, org.compiere.model.I_C_Order> COLUMN_C_Order_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "C_Order_ID", org.compiere.model.I_C_Order.class);
	String COLUMNNAME_C_Order_ID = "C_Order_ID";

	/**
	 * Set Orderline.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setC_OrderLine_ID (int C_OrderLine_ID);

	/**
	 * Get Orderline.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getC_OrderLine_ID();

	ModelColumn<I_M_Delivery_Planning, org.compiere.model.I_C_OrderLine> COLUMN_C_OrderLine_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "C_OrderLine_ID", org.compiere.model.I_C_OrderLine.class);
	String COLUMNNAME_C_OrderLine_ID = "C_OrderLine_ID";

	/**
	 * Set Origin Country.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setC_OriginCountry_ID (int C_OriginCountry_ID);

	/**
	 * Get Origin Country.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getC_OriginCountry_ID();

	ModelColumn<I_M_Delivery_Planning, org.compiere.model.I_C_Country> COLUMN_C_OriginCountry_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "C_OriginCountry_ID", org.compiere.model.I_C_Country.class);
	String COLUMNNAME_C_OriginCountry_ID = "C_OriginCountry_ID";

	/**
	 * Get Created.
	 * Date this record was created
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCreated();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_Created = new ModelColumn<>(I_M_Delivery_Planning.class, "Created", null);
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
	 * Set CT assignment received at.
	 * Time at which the tour assignment was received from Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_AssignedReceivedAt (@Nullable java.sql.Timestamp CT_AssignedReceivedAt);

	/**
	 * Get CT assignment received at.
	 * Time at which the tour assignment was received from Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_AssignedReceivedAt();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_AssignedReceivedAt = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_AssignedReceivedAt", null);
	String COLUMNNAME_CT_AssignedReceivedAt = "CT_AssignedReceivedAt";

	/**
	 * Set CT delivery date.
	 * Delivery date with which the stop was sent to Connect-Transport.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_DeliveryDate (@Nullable java.sql.Timestamp CT_DeliveryDate);

	/**
	 * Get CT delivery date.
	 * Delivery date with which the stop was sent to Connect-Transport.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_DeliveryDate();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_DeliveryDate = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_DeliveryDate", null);
	String COLUMNNAME_CT_DeliveryDate = "CT_DeliveryDate";

	/**
	 * Set CT ETA arrived.
	 * Expected or actual arrival time at the stop as reported by Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_ETA_Arrived (@Nullable java.sql.Timestamp CT_ETA_Arrived);

	/**
	 * Get CT ETA arrived.
	 * Expected or actual arrival time at the stop as reported by Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_ETA_Arrived();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_ETA_Arrived = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_ETA_Arrived", null);
	String COLUMNNAME_CT_ETA_Arrived = "CT_ETA_Arrived";

	/**
	 * Set CT ETA done.
	 * Expected or actual time of completion at the stop as reported by Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_ETA_Done (@Nullable java.sql.Timestamp CT_ETA_Done);

	/**
	 * Get CT ETA done.
	 * Expected or actual time of completion at the stop as reported by Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_ETA_Done();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_ETA_Done = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_ETA_Done", null);
	String COLUMNNAME_CT_ETA_Done = "CT_ETA_Done";

	/**
	 * Set CT last event at.
	 * Time of the last event received from Connect-Transport for the stop.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_LastEventAt (@Nullable java.sql.Timestamp CT_LastEventAt);

	/**
	 * Get CT last event at.
	 * Time of the last event received from Connect-Transport for the stop.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_LastEventAt();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_LastEventAt = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_LastEventAt", null);
	String COLUMNNAME_CT_LastEventAt = "CT_LastEventAt";

	/**
	 * Set CT re-entry from run.
	 * Run date the order was taken out of by a cancel, a failure or a release;
 a re-upload of that run does not carry it.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_ReEntryFromRunDate (@Nullable java.sql.Timestamp CT_ReEntryFromRunDate);

	/**
	 * Get CT re-entry from run.
	 * Run date the order was taken out of by a cancel, a failure or a release;
 a re-upload of that run does not carry it.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_ReEntryFromRunDate();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_ReEntryFromRunDate = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_ReEntryFromRunDate", null);
	String COLUMNNAME_CT_ReEntryFromRunDate = "CT_ReEntryFromRunDate";

	/**
	 * Set CT result at.
	 * Time at which Connect-Transport reported the result of the stop.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_ResultAt (@Nullable java.sql.Timestamp CT_ResultAt);

	/**
	 * Get CT result at.
	 * Time at which Connect-Transport reported the result of the stop.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_ResultAt();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_ResultAt = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_ResultAt", null);
	String COLUMNNAME_CT_ResultAt = "CT_ResultAt";

	/**
	 * Set CT result code.
	 * Result code of the stop as reported by Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_ResultCode (@Nullable java.lang.String CT_ResultCode);

	/**
	 * Get CT result code.
	 * Result code of the stop as reported by Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_ResultCode();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_ResultCode = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_ResultCode", null);
	String COLUMNNAME_CT_ResultCode = "CT_ResultCode";

	/**
	 * Set CT result text.
	 * Result text of the stop as reported by Connect-Transport.
	 *
	 * <br>Type: Text
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_ResultText (@Nullable java.lang.String CT_ResultText);

	/**
	 * Get CT result text.
	 * Result text of the stop as reported by Connect-Transport.
	 *
	 * <br>Type: Text
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_ResultText();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_ResultText = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_ResultText", null);
	String COLUMNNAME_CT_ResultText = "CT_ResultText";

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

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_RunDate = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_RunDate", null);
	String COLUMNNAME_CT_RunDate = "CT_RunDate";

	/**
	 * Set CT send.
	 * Send run to Connect-Transport for a tour instance.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_Send_ID (int CT_Send_ID);

	/**
	 * Get CT send.
	 * Send run to Connect-Transport for a tour instance.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getCT_Send_ID();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_Send_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_Send_ID", null);
	String COLUMNNAME_CT_Send_ID = "CT_Send_ID";

	/**
	 * Set CT sent at.
	 * Time at which the stop was sent to Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_SentAt (@Nullable java.sql.Timestamp CT_SentAt);

	/**
	 * Get CT sent at.
	 * Time at which the stop was sent to Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_SentAt();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_SentAt = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_SentAt", null);
	String COLUMNNAME_CT_SentAt = "CT_SentAt";

	/**
	 * Set CT status.
	 * Status of the stop according to Connect-Transport.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_Status (@Nullable java.lang.String CT_Status);

	/**
	 * Get CT status.
	 * Status of the stop according to Connect-Transport.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_Status();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_Status = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_Status", null);
	String COLUMNNAME_CT_Status = "CT_Status";

	/**
	 * Set CT stop key.
	 * Key of the stop in the Connect-Transport interface.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_StopKey (@Nullable java.lang.String CT_StopKey);

	/**
	 * Get CT stop key.
	 * Key of the stop in the Connect-Transport interface.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_StopKey();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_StopKey = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_StopKey", null);
	String COLUMNNAME_CT_StopKey = "CT_StopKey";

	/**
	 * Set CT stop sequence.
	 * Position of the stop in the Connect-Transport tour.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_StopSeqNo (int CT_StopSeqNo);

	/**
	 * Get CT stop sequence.
	 * Position of the stop in the Connect-Transport tour.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getCT_StopSeqNo();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_StopSeqNo = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_StopSeqNo", null);
	String COLUMNNAME_CT_StopSeqNo = "CT_StopSeqNo";

	/**
	 * Set CT tour.
	 * Tour as reported by Connect-Transport for a tour instance.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_Tour_ID (int CT_Tour_ID);

	/**
	 * Get CT tour.
	 * Tour as reported by Connect-Transport for a tour instance.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getCT_Tour_ID();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_Tour_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_Tour_ID", null);
	String COLUMNNAME_CT_Tour_ID = "CT_Tour_ID";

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

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_CT_TourType = new ModelColumn<>(I_M_Delivery_Planning.class, "CT_TourType", null);
	String COLUMNNAME_CT_TourType = "CT_TourType";

	/**
	 * Set UOM.
	 * Unit of Measure
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setC_UOM_ID (int C_UOM_ID);

	/**
	 * Get UOM.
	 * Unit of Measure
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getC_UOM_ID();

	String COLUMNNAME_C_UOM_ID = "C_UOM_ID";

	/**
	 * Set Delivery Status.
	 *
	 * <br>Type: Color
	 * <br>Mandatory: false
	 * <br>Virtual Column: true
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setDeliveryStatus_Color_ID (int DeliveryStatus_Color_ID);

	/**
	 * Get Delivery Status.
	 *
	 * <br>Type: Color
	 * <br>Mandatory: false
	 * <br>Virtual Column: true
	 */
	int getDeliveryStatus_Color_ID();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_DeliveryStatus_Color_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "DeliveryStatus_Color_ID", null);
	String COLUMNNAME_DeliveryStatus_Color_ID = "DeliveryStatus_Color_ID";

	/**
	 * Set Delivery Time.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setDeliveryTime (@Nullable java.lang.String DeliveryTime);

	/**
	 * Get Delivery Time.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getDeliveryTime();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_DeliveryTime = new ModelColumn<>(I_M_Delivery_Planning.class, "DeliveryTime", null);
	String COLUMNNAME_DeliveryTime = "DeliveryTime";

	/**
	 * Set ETA.
	 * The ETA is used for shipment tracking, delivery planning, and scheduling of warehouse operations. The ETA is automatically synchronized from the Transport Order to the Purchase Order when the transport information is updated. Manual changes of the ETA in the Purchase Order are not allowed — it is always maintained in the corresponding Transport Order.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setETA (@Nullable java.sql.Timestamp ETA);

	/**
	 * Get ETA.
	 * The ETA is used for shipment tracking, delivery planning, and scheduling of warehouse operations. The ETA is automatically synchronized from the Transport Order to the Purchase Order when the transport information is updated. Manual changes of the ETA in the Purchase Order are not allowed — it is always maintained in the corresponding Transport Order.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getETA();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_ETA = new ModelColumn<>(I_M_Delivery_Planning.class, "ETA", null);
	String COLUMNNAME_ETA = "ETA";

	/**
	 * Set ETD.
	 * Estimated Shipping Date
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setETD (@Nullable java.sql.Timestamp ETD);

	/**
	 * Get ETD.
	 * Estimated Shipping Date
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getETD();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_ETD = new ModelColumn<>(I_M_Delivery_Planning.class, "ETD", null);
	String COLUMNNAME_ETD = "ETD";

	/**
	 * Set Incoterm Location.
	 * Anzugebender Ort für Handelsklausel
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setIncotermLocation (@Nullable java.lang.String IncotermLocation);

	/**
	 * Get Incoterm Location.
	 * Anzugebender Ort für Handelsklausel
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getIncotermLocation();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_IncotermLocation = new ModelColumn<>(I_M_Delivery_Planning.class, "IncotermLocation", null);
	String COLUMNNAME_IncotermLocation = "IncotermLocation";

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

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_IsActive = new ModelColumn<>(I_M_Delivery_Planning.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Set Allocated.
	 * Indicates whether the delivery planning is already allocated to a delivery instruction.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsAllocated (boolean IsAllocated);

	/**
	 * Get Allocated.
	 * Indicates whether the delivery planning is already allocated to a delivery instruction.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAllocated();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_IsAllocated = new ModelColumn<>(I_M_Delivery_Planning.class, "IsAllocated", null);
	String COLUMNNAME_IsAllocated = "IsAllocated";

	/**
	 * Set Closed.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsClosed (boolean IsClosed);

	/**
	 * Get Closed.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isClosed();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_IsClosed = new ModelColumn<>(I_M_Delivery_Planning.class, "IsClosed", null);
	String COLUMNNAME_IsClosed = "IsClosed";

	/**
	 * Set CT final sent.
	 * The stop was sent to Connect-Transport with the final send.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsCT_FinalSent (boolean IsCT_FinalSent);

	/**
	 * Get CT final sent.
	 * The stop was sent to Connect-Transport with the final send.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isCT_FinalSent();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_IsCT_FinalSent = new ModelColumn<>(I_M_Delivery_Planning.class, "IsCT_FinalSent", null);
	String COLUMNNAME_IsCT_FinalSent = "IsCT_FinalSent";

	/**
	 * Set Is Delivered.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: true
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setIsDelivered (boolean IsDelivered);

	/**
	 * Get Is Delivered.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: false
	 * <br>Virtual Column: true
	 */
	boolean isDelivered();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_IsDelivered = new ModelColumn<>(I_M_Delivery_Planning.class, "IsDelivered", null);
	String COLUMNNAME_IsDelivered = "IsDelivered";

	/**
	 * Set Ready for Receipt.
	 * Indicates whether the material receipt can be done for this row. A delivery planning is ready once it is allocated to a completed delivery instruction.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsReadyForReceipt (boolean IsReadyForReceipt);

	/**
	 * Get Ready for Receipt.
	 * Indicates whether the material receipt can be done for this row. A delivery planning is ready once it is allocated to a completed delivery instruction.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isReadyForReceipt();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_IsReadyForReceipt = new ModelColumn<>(I_M_Delivery_Planning.class, "IsReadyForReceipt", null);
	String COLUMNNAME_IsReadyForReceipt = "IsReadyForReceipt";

	/**
	 * Set Load Time.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setLoadingTime (@Nullable java.lang.String LoadingTime);

	/**
	 * Get Load Time.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getLoadingTime();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_LoadingTime = new ModelColumn<>(I_M_Delivery_Planning.class, "LoadingTime", null);
	String COLUMNNAME_LoadingTime = "LoadingTime";

	/**
	 * Set Delivery Planning.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setM_Delivery_Planning_ID (int M_Delivery_Planning_ID);

	/**
	 * Get Delivery Planning.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getM_Delivery_Planning_ID();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_M_Delivery_Planning_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "M_Delivery_Planning_ID", null);
	String COLUMNNAME_M_Delivery_Planning_ID = "M_Delivery_Planning_ID";

	/**
	 * Set Shipment/ Receipt.
	 * Material Shipment Document
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_InOut_ID (int M_InOut_ID);

	/**
	 * Get Shipment/ Receipt.
	 * Material Shipment Document
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_InOut_ID();

	ModelColumn<I_M_Delivery_Planning, org.compiere.model.I_M_InOut> COLUMN_M_InOut_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "M_InOut_ID", org.compiere.model.I_M_InOut.class);
	String COLUMNNAME_M_InOut_ID = "M_InOut_ID";

	/**
	 * Set Means of Transportation.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_MeansOfTransportation_ID (int M_MeansOfTransportation_ID);

	/**
	 * Get Means of Transportation.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_MeansOfTransportation_ID();

	ModelColumn<I_M_Delivery_Planning, org.compiere.model.I_M_MeansOfTransportation> COLUMN_M_MeansOfTransportation_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "M_MeansOfTransportation_ID", org.compiere.model.I_M_MeansOfTransportation.class);
	String COLUMNNAME_M_MeansOfTransportation_ID = "M_MeansOfTransportation_ID";

	/**
	 * Set Product.
	 * Product, Service, Item
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_Product_ID (int M_Product_ID);

	/**
	 * Get Product.
	 * Product, Service, Item
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_Product_ID();

	String COLUMNNAME_M_Product_ID = "M_Product_ID";

	/**
	 * Set Material Receipt Candidates.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_ReceiptSchedule_ID (int M_ReceiptSchedule_ID);

	/**
	 * Get Material Receipt Candidates.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_ReceiptSchedule_ID();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_M_ReceiptSchedule_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "M_ReceiptSchedule_ID", null);
	String COLUMNNAME_M_ReceiptSchedule_ID = "M_ReceiptSchedule_ID";

	/**
	 * Set Shipment Candidate.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_ShipmentSchedule_ID (int M_ShipmentSchedule_ID);

	/**
	 * Get Shipment Candidate.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_ShipmentSchedule_ID();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_M_ShipmentSchedule_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "M_ShipmentSchedule_ID", null);
	String COLUMNNAME_M_ShipmentSchedule_ID = "M_ShipmentSchedule_ID";

	/**
	 * Set Shipper.
	 * Method or manner of product delivery
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_Shipper_ID (int M_Shipper_ID);

	/**
	 * Get Shipper.
	 * Method or manner of product delivery
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_Shipper_ID();

	ModelColumn<I_M_Delivery_Planning, org.compiere.model.I_M_Shipper> COLUMN_M_Shipper_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "M_Shipper_ID", org.compiere.model.I_M_Shipper.class);
	String COLUMNNAME_M_Shipper_ID = "M_Shipper_ID";

	/**
	 * Set Transportation Order.
	 *
	 * <br>Type: Table
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_ShipperTransportation_ID (int M_ShipperTransportation_ID);

	/**
	 * Get Transportation Order.
	 *
	 * <br>Type: Table
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_ShipperTransportation_ID();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_M_ShipperTransportation_ID = new ModelColumn<>(I_M_Delivery_Planning.class, "M_ShipperTransportation_ID", null);
	String COLUMNNAME_M_ShipperTransportation_ID = "M_ShipperTransportation_ID";

	/**
	 * Set Warehouse.
	 * Storage Warehouse and Service Point
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_Warehouse_ID (int M_Warehouse_ID);

	/**
	 * Get Warehouse.
	 * Storage Warehouse and Service Point
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_Warehouse_ID();

	String COLUMNNAME_M_Warehouse_ID = "M_Warehouse_ID";

	/**
	 * Set Order Document No.
	 * Document Number of the Order
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setOrderDocumentNo (@Nullable java.lang.String OrderDocumentNo);

	/**
	 * Get Order Document No.
	 * Document Number of the Order
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a lazy loading column and it might affect the performances
	 */
	@Deprecated
	@Nullable java.lang.String getOrderDocumentNo();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_OrderDocumentNo = new ModelColumn<>(I_M_Delivery_Planning.class, "OrderDocumentNo", null);
	String COLUMNNAME_OrderDocumentNo = "OrderDocumentNo";

	/**
	 * Set Order Status.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setOrderStatus (@Nullable java.lang.String OrderStatus);

	/**
	 * Get Order Status.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getOrderStatus();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_OrderStatus = new ModelColumn<>(I_M_Delivery_Planning.class, "OrderStatus", null);
	String COLUMNNAME_OrderStatus = "OrderStatus";

	/**
	 * Set Country Of Origin.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setOriginCountry (@Nullable java.lang.String OriginCountry);

	/**
	 * Get Country Of Origin.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a lazy loading column and it might affect the performances
	 */
	@Deprecated
	@Nullable java.lang.String getOriginCountry();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_OriginCountry = new ModelColumn<>(I_M_Delivery_Planning.class, "OriginCountry", null);
	String COLUMNNAME_OriginCountry = "OriginCountry";

	/**
	 * Set Planned Discharge Quantity.
	 * The quantity planned for discharge.
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setPlannedDischargeQuantity (BigDecimal PlannedDischargeQuantity);

	/**
	 * Get Planned Discharge Quantity.
	 * The quantity planned for discharge.
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getPlannedDischargeQuantity();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_PlannedDischargeQuantity = new ModelColumn<>(I_M_Delivery_Planning.class, "PlannedDischargeQuantity", null);
	String COLUMNNAME_PlannedDischargeQuantity = "PlannedDischargeQuantity";

	/**
	 * Set Planned Load Quantity.
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setPlannedLoadedQuantity (BigDecimal PlannedLoadedQuantity);

	/**
	 * Get Planned Load Quantity.
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getPlannedLoadedQuantity();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_PlannedLoadedQuantity = new ModelColumn<>(I_M_Delivery_Planning.class, "PlannedLoadedQuantity", null);
	String COLUMNNAME_PlannedLoadedQuantity = "PlannedLoadedQuantity";

	/**
	 * Set Order Reference.
	 * Transaction Reference Number (Sales Order, Purchase Order) of your Business Partner
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setPOReference (@Nullable java.lang.String POReference);

	/**
	 * Get Order Reference.
	 * Transaction Reference Number (Sales Order, Purchase Order) of your Business Partner
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a lazy loading column and it might affect the performances
	 */
	@Deprecated
	@Nullable java.lang.String getPOReference();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_POReference = new ModelColumn<>(I_M_Delivery_Planning.class, "POReference", null);
	String COLUMNNAME_POReference = "POReference";

	/**
	 * Set Processed.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setProcessed (boolean Processed);

	/**
	 * Get Processed.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isProcessed();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_Processed = new ModelColumn<>(I_M_Delivery_Planning.class, "Processed", null);
	String COLUMNNAME_Processed = "Processed";

	/**
	 * Set Product Name.
	 * Name of the Product
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setProductName (@Nullable java.lang.String ProductName);

	/**
	 * Get Product Name.
	 * Name of the Product
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a lazy loading column and it might affect the performances
	 */
	@Deprecated
	@Nullable java.lang.String getProductName();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_ProductName = new ModelColumn<>(I_M_Delivery_Planning.class, "ProductName", null);
	String COLUMNNAME_ProductName = "ProductName";

	/**
	 * Set Product Value.
	 * Product identifier;
 "val-<search key>", "ext-<external id>" or internal M_Product_ID
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setProductValue (@Nullable java.lang.String ProductValue);

	/**
	 * Get Product Value.
	 * Product identifier;
 "val-<search key>", "ext-<external id>" or internal M_Product_ID
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a lazy loading column and it might affect the performances
	 */
	@Deprecated
	@Nullable java.lang.String getProductValue();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_ProductValue = new ModelColumn<>(I_M_Delivery_Planning.class, "ProductValue", null);
	String COLUMNNAME_ProductValue = "ProductValue";

	/**
	 * Set Qty Ordered.
	 * Qty Ordered
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setQtyOrdered (BigDecimal QtyOrdered);

	/**
	 * Get Qty Ordered.
	 * Qty Ordered
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getQtyOrdered();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_QtyOrdered = new ModelColumn<>(I_M_Delivery_Planning.class, "QtyOrdered", null);
	String COLUMNNAME_QtyOrdered = "QtyOrdered";

	/**
	 * Set Open Quantity (delivered).
	 * Quantity of the order line not yet delivered: ordered quantity less the actual quantity — discharge for a receipt, load for a shipment.
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setQtyTotalOpen (BigDecimal QtyTotalOpen);

	/**
	 * Get Open Quantity (delivered).
	 * Quantity of the order line not yet delivered: ordered quantity less the actual quantity — discharge for a receipt, load for a shipment.
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getQtyTotalOpen();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_QtyTotalOpen = new ModelColumn<>(I_M_Delivery_Planning.class, "QtyTotalOpen", null);
	String COLUMNNAME_QtyTotalOpen = "QtyTotalOpen";

	/**
	 * Set Open Quantity (planned).
	 * Quantity of the order line not yet covered by any delivery planning: ordered quantity less the planned quantities of all plannings for that line.
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setQtyTotalOpenPlanned (BigDecimal QtyTotalOpenPlanned);

	/**
	 * Get Open Quantity (planned).
	 * Quantity of the order line not yet covered by any delivery planning: ordered quantity less the planned quantities of all plannings for that line.
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getQtyTotalOpenPlanned();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_QtyTotalOpenPlanned = new ModelColumn<>(I_M_Delivery_Planning.class, "QtyTotalOpenPlanned", null);
	String COLUMNNAME_QtyTotalOpenPlanned = "QtyTotalOpenPlanned";

	/**
	 * Set Release No.
	 * Internal Release Number
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setReleaseNo (@Nullable java.lang.String ReleaseNo);

	/**
	 * Get Release No.
	 * Internal Release Number
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getReleaseNo();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_ReleaseNo = new ModelColumn<>(I_M_Delivery_Planning.class, "ReleaseNo", null);
	String COLUMNNAME_ReleaseNo = "ReleaseNo";

	/**
	 * Set Loading Address.
	 * The address where goods are loaded for this delivery planning.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setShipFrom_Location_ID (int ShipFrom_Location_ID);

	/**
	 * Get Loading Address.
	 * The address where goods are loaded for this delivery planning.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a lazy loading column and it might affect the performances
	 */
	@Deprecated
	int getShipFrom_Location_ID();

	String COLUMNNAME_ShipFrom_Location_ID = "ShipFrom_Location_ID";

	/**
	 * Set Delivery Address.
	 * The address goods are delivered to for this delivery planning.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setShipTo_Location_ID (int ShipTo_Location_ID);

	/**
	 * Get Delivery Address.
	 * The address goods are delivered to for this delivery planning.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a lazy loading column and it might affect the performances
	 */
	@Deprecated
	int getShipTo_Location_ID();

	String COLUMNNAME_ShipTo_Location_ID = "ShipTo_Location_ID";

	/**
	 * Set Ship-to location.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setShipToLocation_Name (@Nullable java.lang.String ShipToLocation_Name);

	/**
	 * Get Ship-to location.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a lazy loading column and it might affect the performances
	 */
	@Deprecated
	@Nullable java.lang.String getShipToLocation_Name();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_ShipToLocation_Name = new ModelColumn<>(I_M_Delivery_Planning.class, "ShipToLocation_Name", null);
	String COLUMNNAME_ShipToLocation_Name = "ShipToLocation_Name";

	/**
	 * Set Transport Details.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setTransportDetails (@Nullable java.lang.String TransportDetails);

	/**
	 * Get Transport Details.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getTransportDetails();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_TransportDetails = new ModelColumn<>(I_M_Delivery_Planning.class, "TransportDetails", null);
	String COLUMNNAME_TransportDetails = "TransportDetails";

	/**
	 * Set Direction.
	 * Direction of the transport: Incoming, Outgoing or Dropship.
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setTransportDirection (java.lang.String TransportDirection);

	/**
	 * Get Direction.
	 * Direction of the transport: Incoming, Outgoing or Dropship.
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getTransportDirection();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_TransportDirection = new ModelColumn<>(I_M_Delivery_Planning.class, "TransportDirection", null);
	String COLUMNNAME_TransportDirection = "TransportDirection";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_Updated = new ModelColumn<>(I_M_Delivery_Planning.class, "Updated", null);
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

	/**
	 * Set UserElementString1.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setUserElementString1 (@Nullable java.lang.String UserElementString1);

	/**
	 * Get UserElementString1.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getUserElementString1();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_UserElementString1 = new ModelColumn<>(I_M_Delivery_Planning.class, "UserElementString1", null);
	String COLUMNNAME_UserElementString1 = "UserElementString1";

	/**
	 * Set UserElementString2.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setUserElementString2 (@Nullable java.lang.String UserElementString2);

	/**
	 * Get UserElementString2.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getUserElementString2();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_UserElementString2 = new ModelColumn<>(I_M_Delivery_Planning.class, "UserElementString2", null);
	String COLUMNNAME_UserElementString2 = "UserElementString2";

	/**
	 * Set UserElementString3.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setUserElementString3 (@Nullable java.lang.String UserElementString3);

	/**
	 * Get UserElementString3.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getUserElementString3();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_UserElementString3 = new ModelColumn<>(I_M_Delivery_Planning.class, "UserElementString3", null);
	String COLUMNNAME_UserElementString3 = "UserElementString3";

	/**
	 * Set UserElementString4.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setUserElementString4 (@Nullable java.lang.String UserElementString4);

	/**
	 * Get UserElementString4.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getUserElementString4();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_UserElementString4 = new ModelColumn<>(I_M_Delivery_Planning.class, "UserElementString4", null);
	String COLUMNNAME_UserElementString4 = "UserElementString4";

	/**
	 * Set UserElementString5.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setUserElementString5 (@Nullable java.lang.String UserElementString5);

	/**
	 * Get UserElementString5.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getUserElementString5();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_UserElementString5 = new ModelColumn<>(I_M_Delivery_Planning.class, "UserElementString5", null);
	String COLUMNNAME_UserElementString5 = "UserElementString5";

	/**
	 * Set UserElementString6.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setUserElementString6 (@Nullable java.lang.String UserElementString6);

	/**
	 * Get UserElementString6.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getUserElementString6();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_UserElementString6 = new ModelColumn<>(I_M_Delivery_Planning.class, "UserElementString6", null);
	String COLUMNNAME_UserElementString6 = "UserElementString6";

	/**
	 * Set UserElementString7.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setUserElementString7 (@Nullable java.lang.String UserElementString7);

	/**
	 * Get UserElementString7.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getUserElementString7();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_UserElementString7 = new ModelColumn<>(I_M_Delivery_Planning.class, "UserElementString7", null);
	String COLUMNNAME_UserElementString7 = "UserElementString7";

	/**
	 * Set Warehouse Name.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setWarehouseName (@Nullable java.lang.String WarehouseName);

	/**
	 * Get Warehouse Name.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: true (lazy loading)
	 * @deprecated Please don't use it because this is a lazy loading column and it might affect the performances
	 */
	@Deprecated
	@Nullable java.lang.String getWarehouseName();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_WarehouseName = new ModelColumn<>(I_M_Delivery_Planning.class, "WarehouseName", null);
	String COLUMNNAME_WarehouseName = "WarehouseName";

	/**
	 * Set Way Bill No.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setWayBillNo (@Nullable java.lang.String WayBillNo);

	/**
	 * Get Way Bill No.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getWayBillNo();

	ModelColumn<I_M_Delivery_Planning, Object> COLUMN_WayBillNo = new ModelColumn<>(I_M_Delivery_Planning.class, "WayBillNo", null);
	String COLUMNNAME_WayBillNo = "WayBillNo";
}
