/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. OpenMRS is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) OpenMRS Inc. OpenMRS is a registered trademark and the OpenMRS
 * graphic logo is a trademark of OpenMRS Inc.
 */
package org.openmrs.module.attachments;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang.BooleanUtils;
import org.apache.commons.lang.StringEscapeUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.codehaus.jackson.JsonParser;
import org.codehaus.jackson.map.ObjectMapper;
import org.codehaus.jackson.type.TypeReference;
import org.openmrs.Concept;
import org.openmrs.ConceptComplex;
import org.openmrs.Encounter;
import org.openmrs.EncounterRole;
import org.openmrs.EncounterType;
import org.openmrs.Patient;
import org.openmrs.Provider;
import org.openmrs.Visit;
import org.openmrs.api.APIException;
import org.openmrs.api.AdministrationService;
import org.openmrs.api.ConceptService;
import org.openmrs.api.EncounterService;
import org.openmrs.api.LocationService;
import org.openmrs.api.ObsService;
import org.openmrs.api.PatientService;
import org.openmrs.api.ProviderService;
import org.openmrs.api.VisitService;
import org.openmrs.api.context.Context;
import org.openmrs.module.attachments.AttachmentsConstants.ContentFamily;
import org.openmrs.module.attachments.obs.ComplexDataHelper;
import org.openmrs.module.attachments.obs.ComplexViewHelper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * Inject this class to access services and global properties.
 */
@Component(AttachmentsConstants.COMPONENT_ATT_CONTEXT)
public class AttachmentsContext {

	protected final Log log = LogFactory.getLog(getClass());

	@Autowired
	@Qualifier("obsService")
	protected ObsService obsService;

	@Autowired
	@Qualifier("locationService")
	protected LocationService locationService;

	@Autowired
	@Qualifier("conceptService")
	protected ConceptService conceptService;

	@Autowired
	@Qualifier("encounterService")
	protected EncounterService encounterService;

	@Autowired
	@Qualifier("visitService")
	protected VisitService visitService;

	@Autowired
	@Qualifier("patientService")
	protected PatientService patientService;

	@Autowired
	@Qualifier("providerService")
	protected ProviderService providerService;

	@Autowired
	@Qualifier("adminService")
	protected AdministrationService administrationService;

	@Autowired
	@Qualifier(AttachmentsConstants.COMPONENT_COMPLEXDATA_HELPER)
	protected ComplexDataHelper complexDataHelper;

	@Autowired
	@Qualifier(AttachmentsConstants.COMPONENT_COMPLEXVIEW_HELPER)
	protected ComplexViewHelper complexViewHelper;

	@Autowired
	@Qualifier(AttachmentsConstants.COMPONENT_VISIT_COMPATIBILITY)
	protected VisitCompatibility visitCompatibility;

	/*
	 * Exposing all needed services through OUR context
	 */

	public ConceptService getConceptService() {
		return conceptService;
	}

	public ObsService getObsService() {
		return obsService;
	}

	public VisitService getVisitService() {
		return visitService;
	}

	public ProviderService getProviderService() {
		return providerService;
	}

	public PatientService getPatientService() {
		return patientService;
	}

	public EncounterService getEncounterService() {
		return encounterService;
	}

	public LocationService getLocationService() {
		return locationService;
	}

	public ComplexDataHelper getComplexDataHelper() {
		return complexDataHelper;
	}

	public ComplexViewHelper getComplexViewHelper() {
		return complexViewHelper;
	}

	public AdministrationService getAdministrationService() {
		return administrationService;
	}

	public AttachmentsService getAttachmentsService() {
		return Context.getService(AttachmentsService.class);
	}

	public boolean doAllowEmptyCaption() {
		return this.getBooleanByGlobalProperty(AttachmentsConstants.GP_ALLOW_NO_CAPTION);
	}

	public boolean isOneEncounterPerVisit() {
		String flowStr = getAdministrationService().getGlobalProperty(AttachmentsConstants.GP_ENCOUNTER_SAVING_FLOW);
		return StringUtils.equalsIgnoreCase(flowStr, "unique");
	}

	public Encounter getAttachmentEncounter(Patient patient, Visit visit, Provider provider) {
		Encounter encounter = new Encounter();
		encounter.setVisit(visit);
		encounter.setEncounterType(getEncounterType());
		encounter.setPatient(patient);
		encounter.setLocation(visit != null ? visit.getLocation() : null);

		boolean saveEncounter = true;
		if (visit != null && isOneEncounterPerVisit()) {
			List<Encounter> encounters = visitCompatibility.getNonVoidedEncounters(visit);
			for (Encounter e : encounters) {
				if (e.getEncounterType().getUuid() == getEncounterType().getUuid()) {
					encounter = e;
					saveEncounter = false;
					break;
				}
			}
		}
		if (provider != null) {
			encounter.setProvider(getEncounterRole(), provider);
		}
		if (saveEncounter) {
			if (visit != null && visit.getStopDatetime() != null) {
				encounter.setEncounterDatetime(visit.getStopDatetime());
			} else {
				encounter.setEncounterDatetime(new Date());
			}
			encounter = getEncounterService().saveEncounter(encounter);
		}
		return encounter;
	}

	/*
	 * @return An array of comma-separated values for the named global property
	 */
	protected String[] getCommaSeparatedGlobalPropertyValues(String globalPropertyName) {
		String globalProperty = administrationService.getGlobalProperty(globalPropertyName);
		return StringUtils.isEmpty(globalProperty) ? new String[0] : globalProperty.split(",");
	}

	/*
	 * See super#getIntegerByGlobalProperty(String globalPropertyName)
	 */
	protected Double getDoubleByGlobalProperty(String globalPropertyName) {
		String globalProperty = administrationService.getGlobalProperty(globalPropertyName);
		try {
			return Double.valueOf(globalProperty);
		} catch (Exception e) {
			throw new APIException("Global property " + globalPropertyName + " with value " + globalProperty
					+ " is not parsable as a Double", e);
		}
	}

	/*
	 * See super#getIntegerByGlobalProperty(String globalPropertyName)
	 */
	protected Boolean getBooleanByGlobalProperty(String globalPropertyName) {
		String globalProperty = administrationService.getGlobalProperty(globalPropertyName);
		return BooleanUtils.toBoolean(globalProperty);
	}

	protected Concept getConceptByGlobalProperty(String globalPropertyName) {
		String globalProperty = administrationService.getGlobalProperty(globalPropertyName);
		Concept concept = conceptService.getConceptByUuid(globalProperty);
		if (concept == null) {
			throw new APIException("Configuration required: " + globalPropertyName);
		}
		return concept;
	}

	protected EncounterType getEncounterTypeByGlobalProperty(String globalPropertyName, boolean required) {
		String globalProperty = administrationService.getGlobalProperty(globalPropertyName);
		EncounterType encounterType = encounterService.getEncounterTypeByUuid(globalProperty);
		if (required && encounterType == null) {
			throw new APIException("Configuration required: " + globalPropertyName);
		}
		return encounterType;
	}

	protected int getIntegerByGlobalProperty(String globalPropertyName) {
		String globalProperty = getGlobalProperty(globalPropertyName, true);
		try {
			return Integer.parseInt(globalProperty);
		} catch (Exception e) {
			throw new APIException("Global property " + globalPropertyName + " with value " + globalProperty
					+ " is not parsable as an Integer", e);
		}
	}

	protected String getGlobalProperty(String globalPropertyName, boolean required) {
		String globalProperty = administrationService.getGlobalProperty(globalPropertyName);
		if (required && StringUtils.isEmpty(globalProperty)) {
			throw new APIException("Configuration required: " + globalPropertyName);
		}
		return globalProperty;
	}

	/**
	 * @return The default concept complex used to save uploaded documents.
	 */
	public ConceptComplex getDefaultConceptComplex() {
		String globalPropertyName = AttachmentsConstants.GP_DEFAULT_CONCEPT_COMPLEX_UUID;
		Concept concept = getConceptByGlobalProperty(globalPropertyName);
		ConceptComplex conceptComplex = getConceptService().getConceptComplex(concept.getConceptId());
		if (conceptComplex == null) {
			throw new APIException("Configuration required: " + globalPropertyName);
		}
		return conceptComplex;
	}

	/**
	 * Returns a simple String-String map from its JSON representation saved as a
	 * global property.
	 */
	protected Map<String, String> getMapByGlobalProperty(String globalPropertyName) {
		Map<String, String> map = Collections.<String, String>emptyMap();
		String globalProperty = administrationService.getGlobalProperty(globalPropertyName);

		ObjectMapper mapper = new ObjectMapper();
		mapper.configure(JsonParser.Feature.ALLOW_UNQUOTED_FIELD_NAMES, true);
		TypeReference<HashMap<String, String>> typeRef = new TypeReference<HashMap<String, String>>() {
		};
		try {
			map = mapper.readValue(globalProperty, typeRef);
		} catch (Exception e) {
			log.error("Could not parse global property '" + globalPropertyName + "' into a Map<String, String>.", e);
		}
		return map;
	}

	/**
	 * @param contentFamily
	 *            The content family ('IMAGE', 'PDF', 'OTHER', ... etc).
	 * @return The concept complex configured to save files belonging to the content
	 *         family, and if none is found the default concept complex is returned.
	 */
	public ConceptComplex getConceptComplex(ContentFamily contentFamily) {
		Map<String, String> map = getMapByGlobalProperty(AttachmentsConstants.GP_CONCEPT_COMPLEX_UUID_MAP);
		Concept concept = getConceptService().getConceptByUuid(map.get(contentFamily.toString()));
		if (concept != null) {
			return getConceptService().getConceptComplex(concept.getConceptId());
		}
		return getDefaultConceptComplex();
	}

	public List<String> getConceptComplexList() {
		List<String> list = Collections.<String>emptyList();
		final String globalPropertyName = AttachmentsConstants.GP_CONCEPT_COMPLEX_UUID_LIST;
		String globalProperty = administrationService.getGlobalProperty(globalPropertyName);

		ObjectMapper mapper = new ObjectMapper();
		TypeReference<ArrayList<String>> typeRef = new TypeReference<ArrayList<String>>() {
		};
		try {
			list = mapper.readValue(StringEscapeUtils.unescapeHtml(globalProperty), typeRef);
		} catch (Exception e) {
			log.error("Could not parse global property '" + globalPropertyName + "' into a List<String>.", e);
		}
		return list;
	}

	/**
	 * @return The encounter type for encounters recording the upload of an image.
	 */
	public EncounterType getEncounterType() {
		EncounterType encounterType = getEncounterTypeByGlobalProperty(AttachmentsConstants.GP_ENCOUNTER_TYPE_UUID,
				false);
		return encounterType;
	}

	public Boolean associateWithVisit() {
		String associateWithVisitGP = administrationService
				.getGlobalProperty(AttachmentsConstants.GP_ASSOCIATE_WITH_VISIT);
		return associateWithVisitGP != null ? Boolean.valueOf(associateWithVisitGP) : true;
	}

	/**
	 * @return The max file size allowed to be uploaded (in Megabytes).
	 */
	public Double getMaxUploadFileSize() {
		return getDoubleByGlobalProperty(AttachmentsConstants.GP_MAX_UPLOAD_FILE_SIZE);
	}

	/**
	 * @return The allowed file extensions.
	 */
	public String[] getAllowedFileExtensions() {
		return getCommaSeparatedGlobalPropertyValues(AttachmentsConstants.GP_ALLOWED_FILE_EXTENSIONS);
	}

	/**
	 * @return The denied file names.
	 */
	public String[] getDeniedFileNames() {
		return getCommaSeparatedGlobalPropertyValues(AttachmentsConstants.GP_DENIED_FILE_NAMES);
	}

	/**
	 * @return The max file size allowed to be stored (in Megabytes).
	 */
	public Double getMaxStorageFileSize() {
		return getDoubleByGlobalProperty(AttachmentsConstants.GP_MAX_STORAGE_FILE_SIZE);
	}

	public boolean isWebcamAllowed() {
		return getBooleanByGlobalProperty(AttachmentsConstants.GP_WEBCAM_ALLOWED);
	}

	public double getMaxCompressionRatio() {
		double maxStorageSize = getMaxStorageFileSize();
		double maxUploadSize = getMaxUploadFileSize();
		if (maxStorageSize > 0)
			return Math.max(maxStorageSize, maxUploadSize) / maxStorageSize;
		else
			return 1;
	}

	public Integer getDashboardThumbnailCount() {
		return getIntegerByGlobalProperty(AttachmentsConstants.GP_DASHBOARD_THUMBNAIL_COUNT);
	}

	public Integer getMaxRestResultsCount() {
		return getIntegerByGlobalProperty(AttachmentsConstants.GP_RESTWS_MAX_RESULTS_DEFAULT_GLOBAL_PROPERTY_NAME);
	}

	// TODO: Figure out if this is good enough
	public EncounterRole getEncounterRole() {
		EncounterRole unknownRole = getEncounterService()
				.getEncounterRoleByUuid(EncounterRole.UNKNOWN_ENCOUNTER_ROLE_UUID);
		if (unknownRole == null) {
			throw new APIException(
					"No 'Unknown' encounter role with uuid " + EncounterRole.UNKNOWN_ENCOUNTER_ROLE_UUID + ".");
		}
		return unknownRole;
	}

	public static String getExtension(String mimeType) {
		String ext = "bin";
		List<String> extensions = mimeTypes.get(mimeType);
		if (extensions != null && !extensions.isEmpty()) {
			ext = extensions.get(extensions.size() - 1);
		}
		return ext;
	}

	/**
	 * @return The 'view' that should be affected when performing CRUD operation on
	 *         complex obs.
	 */
	public String getCRUDDocumentView() {
		return AttachmentsConstants.ATT_VIEW_ORIGINAL;
	}

	public static double getCompressionRatio(double fileByteSize, double maxByteSize) {
		double compressionRatio = 1;
		if (fileByteSize > 0) {
			compressionRatio = Math.min(1, maxByteSize / fileByteSize);
		}
		return compressionRatio;
	}

	/**
	 * @param mimeType
	 *            The MIME type of the uploaded content.
	 * @return The type/family of uploaded content based on the MIME type.
	 */
	public static ContentFamily getContentFamily(String mimeType) {
		ContentFamily contentFamily = ContentFamily.OTHER;
		if (StringUtils.equals(mimeType, "application/pdf")) {
			contentFamily = ContentFamily.PDF;
		}
		if (StringUtils.startsWith(mimeType, "image/")) {
			contentFamily = ContentFamily.IMAGE;
		}
		return contentFamily;
	}

	public static Map<String, ContentFamily> getContentFamilyMap() {
		Map<String, ContentFamily> map = new HashMap<String, ContentFamily>();
		for (String mimeType : mimeTypes.keySet()) {
			map.put(mimeType, getContentFamily(mimeType));
		}
		return map;
	}

	public static boolean isMimeTypeHandled(String mimeType) {
		return mimeTypes.containsKey(mimeType);
	}

	/**
	 * Checks whether a recognized MIME type is registered for the supplied
	 * extension.
	 */
	public static boolean isMimeTypeCompatibleWithExtension(String mimeType, String extension) {
		if (mimeType == null || extension == null) {
			return false;
		}
		List<String> extensions = mimeTypes.get(mimeType.toLowerCase(java.util.Locale.ROOT));
		return extensions != null && extensions.contains(extension.toLowerCase(java.util.Locale.ROOT));
	}

	private static void addMimeType(String mimeType, String extension) {
		List<String> extensions = mimeTypes.get(mimeType);
		if (extensions == null) {
			extensions = new ArrayList<String>();
			mimeTypes.put(mimeType, extensions);
		}
		if (!extensions.contains(extension)) {
			extensions.add(extension);
		}
	}

	private static final Map<String, List<String>> mimeTypes;
	static {
		mimeTypes = new LinkedHashMap<String, List<String>>();
		addMimeType("x-world/x-3dmf", "3dm");
		addMimeType("x-world/x-3dmf", "3dmf");
		addMimeType("application/octet-stream", "a");
		addMimeType("application/octet-stream", "dat");
		addMimeType("application/x-authorware-bin", "aab");
		addMimeType("application/x-authorware-map", "aam");
		addMimeType("application/x-authorware-seg", "aas");
		addMimeType("text/vnd.abc", "abc");
		addMimeType("text/html", "acgi");
		addMimeType("video/animaflex", "afl");
		addMimeType("application/postscript", "ai");
		addMimeType("audio/aiff", "aif");
		addMimeType("audio/x-aiff", "aif");
		addMimeType("audio/aiff", "aifc");
		addMimeType("audio/x-aiff", "aifc");
		addMimeType("audio/aiff", "aiff");
		addMimeType("audio/x-aiff", "aiff");
		addMimeType("application/x-aim", "aim");
		addMimeType("text/x-audiosoft-intra", "aip");
		addMimeType("application/x-navi-animation", "ani");
		addMimeType("application/x-nokia-9000-communicator-add-on-software", "aos");
		addMimeType("application/mime", "aps");
		addMimeType("application/octet-stream", "arc");
		addMimeType("application/arj", "arj");
		addMimeType("application/octet-stream", "arj");
		addMimeType("image/x-jg", "art");
		addMimeType("video/x-ms-asf", "asf");
		addMimeType("text/x-asm", "asm");
		addMimeType("text/asp", "asp");
		addMimeType("application/x-mplayer2", "asx");
		addMimeType("video/x-ms-asf", "asx");
		addMimeType("video/x-ms-asf-plugin", "asx");
		addMimeType("audio/basic", "au");
		addMimeType("audio/x-au", "au");
		addMimeType("application/x-troff-msvideo", "avi");
		addMimeType("video/avi", "avi");
		addMimeType("video/msvideo", "avi");
		addMimeType("video/x-msvideo", "avi");
		addMimeType("video/avs-video", "avs");
		addMimeType("application/x-bcpio", "bcpio");
		addMimeType("application/mac-binary", "bin");
		addMimeType("application/macbinary", "bin");
		addMimeType("application/octet-stream", "bin");
		addMimeType("application/x-binary", "bin");
		addMimeType("application/x-macbinary", "bin");
		addMimeType("image/bmp", "bm");
		addMimeType("image/bmp", "bmp");
		addMimeType("image/x-windows-bmp", "bmp");
		addMimeType("application/book", "boo");
		addMimeType("application/book", "book");
		addMimeType("application/x-bzip2", "boz");
		addMimeType("application/x-bsh", "bsh");
		addMimeType("application/x-bzip", "bz");
		addMimeType("application/x-bzip2", "bz2");
		addMimeType("text/plain", "c");
		addMimeType("text/x-c", "c");
		addMimeType("text/plain", "c++");
		addMimeType("application/vnd.ms-pki.seccat", "cat");
		addMimeType("text/plain", "cc");
		addMimeType("text/x-c", "cc");
		addMimeType("application/clariscad", "ccad");
		addMimeType("application/x-cocoa", "cco");
		addMimeType("application/cdf", "cdf");
		addMimeType("application/x-cdf", "cdf");
		addMimeType("application/x-netcdf", "cdf");
		addMimeType("application/pkix-cert", "cer");
		addMimeType("application/x-x509-ca-cert", "cer");
		addMimeType("application/x-chat", "cha");
		addMimeType("application/x-chat", "chat");
		addMimeType("application/java", "class");
		addMimeType("application/java-byte-code", "class");
		addMimeType("application/x-java-class", "class");
		addMimeType("application/octet-stream", "com");
		addMimeType("text/plain", "com");
		addMimeType("text/plain", "conf");
		addMimeType("application/x-cpio", "cpio");
		addMimeType("text/x-c", "cpp");
		addMimeType("application/mac-compactpro", "cpt");
		addMimeType("application/x-compactpro", "cpt");
		addMimeType("application/x-cpt", "cpt");
		addMimeType("application/pkcs-crl", "crl");
		addMimeType("application/pkix-crl", "crl");
		addMimeType("application/pkix-cert", "crt");
		addMimeType("application/x-x509-ca-cert", "crt");
		addMimeType("application/x-x509-user-cert", "crt");
		addMimeType("application/x-csh", "csh");
		addMimeType("text/x-script.csh", "csh");
		addMimeType("application/x-pointplus", "css");
		addMimeType("text/css", "css");
		addMimeType("text/plain", "cxx");
		addMimeType("application/x-director", "dcr");
		addMimeType("application/x-deepv", "deepv");
		addMimeType("text/plain", "def");
		addMimeType("application/x-x509-ca-cert", "der");
		addMimeType("video/x-dv", "dif");
		addMimeType("application/x-director", "dir");
		addMimeType("video/dl", "dl");
		addMimeType("video/x-dl", "dl");
		addMimeType("application/msword", "doc");
		addMimeType("application/msword", "dot");
		addMimeType("application/commonground", "dp");
		addMimeType("application/drafting", "drw");
		addMimeType("application/octet-stream", "dump");
		addMimeType("video/x-dv", "dv");
		addMimeType("application/x-dvi", "dvi");
		addMimeType("drawing/x-dwf (old)", "dwf");
		addMimeType("model/vnd.dwf", "dwf");
		addMimeType("application/acad", "dwg");
		addMimeType("image/vnd.dwg", "dwg");
		addMimeType("image/x-dwg", "dwg");
		addMimeType("application/dxf", "dxf");
		addMimeType("image/vnd.dwg", "dxf");
		addMimeType("image/x-dwg", "dxf");
		addMimeType("application/x-director", "dxr");
		addMimeType("text/x-script.elisp", "el");
		addMimeType("application/x-bytecode.elisp (compiled elisp)", "elc");
		addMimeType("application/x-elc", "elc");
		addMimeType("application/x-envoy", "env");
		addMimeType("application/postscript", "eps");
		addMimeType("application/x-esrehber", "es");
		addMimeType("text/x-setext", "etx");
		addMimeType("application/envoy", "evy");
		addMimeType("application/x-envoy", "evy");
		addMimeType("application/octet-stream", "exe");
		addMimeType("text/plain", "f");
		addMimeType("text/x-fortran", "f");
		addMimeType("text/x-fortran", "f77");
		addMimeType("text/plain", "f90");
		addMimeType("text/x-fortran", "f90");
		addMimeType("application/vnd.fdf", "fdf");
		addMimeType("application/fractals", "fif");
		addMimeType("image/fif", "fif");
		addMimeType("video/fli", "fli");
		addMimeType("video/x-fli", "fli");
		addMimeType("image/florian", "flo");
		addMimeType("text/vnd.fmi.flexstor", "flx");
		addMimeType("video/x-atomic3d-feature", "fmf");
		addMimeType("text/plain", "for");
		addMimeType("text/x-fortran", "for");
		addMimeType("image/vnd.fpx", "fpx");
		addMimeType("image/vnd.net-fpx", "fpx");
		addMimeType("application/freeloader", "frl");
		addMimeType("audio/make", "funk");
		addMimeType("text/plain", "g");
		addMimeType("image/g3fax", "g3");
		addMimeType("image/gif", "gif");
		addMimeType("video/gl", "gl");
		addMimeType("video/x-gl", "gl");
		addMimeType("audio/x-gsm", "gsd");
		addMimeType("audio/x-gsm", "gsm");
		addMimeType("application/x-gsp", "gsp");
		addMimeType("application/x-gss", "gss");
		addMimeType("application/x-gtar", "gtar");
		addMimeType("application/x-compressed", "gz");
		addMimeType("application/x-gzip", "gz");
		addMimeType("application/x-gzip", "gzip");
		addMimeType("multipart/x-gzip", "gzip");
		addMimeType("text/plain", "h");
		addMimeType("text/x-h", "h");
		addMimeType("application/x-hdf", "hdf");
		addMimeType("application/x-helpfile", "help");
		addMimeType("application/vnd.hp-hpgl", "hgl");
		addMimeType("text/plain", "hh");
		addMimeType("text/x-h", "hh");
		addMimeType("text/x-script", "hlb");
		addMimeType("application/hlp", "hlp");
		addMimeType("application/x-helpfile", "hlp");
		addMimeType("application/x-winhelp", "hlp");
		addMimeType("application/vnd.hp-hpgl", "hpg");
		addMimeType("application/vnd.hp-hpgl", "hpgl");
		addMimeType("application/binhex", "hqx");
		addMimeType("application/binhex4", "hqx");
		addMimeType("application/mac-binhex", "hqx");
		addMimeType("application/mac-binhex40", "hqx");
		addMimeType("application/x-binhex40", "hqx");
		addMimeType("application/x-mac-binhex40", "hqx");
		addMimeType("application/hta", "hta");
		addMimeType("text/x-component", "htc");
		addMimeType("text/html", "htm");
		addMimeType("text/html", "html");
		addMimeType("text/html", "htmls");
		addMimeType("text/webviewhtml", "htt");
		addMimeType("text/html", "htx");
		addMimeType("x-conference/x-cooltalk", "ice");
		addMimeType("image/x-icon", "ico");
		addMimeType("text/plain", "idc");
		addMimeType("image/ief", "ief");
		addMimeType("image/ief", "iefs");
		addMimeType("application/iges", "iges");
		addMimeType("model/iges", "iges");
		addMimeType("application/iges", "igs");
		addMimeType("model/iges", "igs");
		addMimeType("application/x-ima", "ima");
		addMimeType("application/x-httpd-imap", "imap");
		addMimeType("application/inf", "inf");
		addMimeType("application/x-internett-signup", "ins");
		addMimeType("application/x-ip2", "ip");
		addMimeType("video/x-isvideo", "isu");
		addMimeType("audio/it", "it");
		addMimeType("application/x-inventor", "iv");
		addMimeType("i-world/i-vrml", "ivr");
		addMimeType("application/x-livescreen", "ivy");
		addMimeType("audio/x-jam", "jam");
		addMimeType("text/plain", "jav");
		addMimeType("text/x-java-source", "jav");
		addMimeType("text/plain", "java");
		addMimeType("text/x-java-source", "java");
		addMimeType("application/x-java-commerce", "jcm");
		addMimeType("image/jpeg", "jfif");
		addMimeType("image/pjpeg", "jfif");
		addMimeType("image/jpeg", "jfif-tbnl");
		addMimeType("image/jpeg", "jpe");
		addMimeType("image/pjpeg", "jpe");
		addMimeType("image/jpeg", "jpeg");
		addMimeType("image/pjpeg", "jpeg");
		addMimeType("image/jpeg", "jpg");
		addMimeType("image/pjpeg", "jpg");
		addMimeType("image/x-jps", "jps");
		addMimeType("application/x-javascript", "js");
		addMimeType("application/javascript", "js");
		addMimeType("application/ecmascript", "js");
		addMimeType("text/javascript", "js");
		addMimeType("text/ecmascript", "js");
		addMimeType("image/jutvision", "jut");
		addMimeType("audio/midi", "kar");
		addMimeType("music/x-karaoke", "kar");
		addMimeType("application/x-ksh", "ksh");
		addMimeType("text/x-script.ksh", "ksh");
		addMimeType("audio/nspaudio", "la");
		addMimeType("audio/x-nspaudio", "la");
		addMimeType("audio/x-liveaudio", "lam");
		addMimeType("application/x-latex", "latex");
		addMimeType("application/lha", "lha");
		addMimeType("application/octet-stream", "lha");
		addMimeType("application/x-lha", "lha");
		addMimeType("application/octet-stream", "lhx");
		addMimeType("text/plain", "list");
		addMimeType("audio/nspaudio", "lma");
		addMimeType("audio/x-nspaudio", "lma");
		addMimeType("text/plain", "log");
		addMimeType("application/x-lisp", "lsp");
		addMimeType("text/x-script.lisp", "lsp");
		addMimeType("text/plain", "lst");
		addMimeType("text/x-la-asf", "lsx");
		addMimeType("application/x-latex", "ltx");
		addMimeType("application/octet-stream", "lzh");
		addMimeType("application/x-lzh", "lzh");
		addMimeType("application/lzx", "lzx");
		addMimeType("application/octet-stream", "lzx");
		addMimeType("application/x-lzx", "lzx");
		addMimeType("text/plain", "m");
		addMimeType("text/x-m", "m");
		addMimeType("video/mpeg", "m1v");
		addMimeType("audio/mpeg", "m2a");
		addMimeType("video/mpeg", "m2v");
		addMimeType("audio/x-mpequrl", "m3u");
		addMimeType("application/x-troff-man", "man");
		addMimeType("application/x-navimap", "map");
		addMimeType("text/plain", "mar");
		addMimeType("application/mbedlet", "mbd");
		addMimeType("application/x-magic-cap-package-1.0", "mc$");
		addMimeType("application/mcad", "mcd");
		addMimeType("application/x-mathcad", "mcd");
		addMimeType("image/vasa", "mcf");
		addMimeType("text/mcf", "mcf");
		addMimeType("application/netmc", "mcp");
		addMimeType("application/x-troff-me", "me");
		addMimeType("message/rfc822", "mht");
		addMimeType("message/rfc822", "mhtml");
		addMimeType("application/x-midi", "mid");
		addMimeType("audio/midi", "mid");
		addMimeType("audio/x-mid", "mid");
		addMimeType("audio/x-midi", "mid");
		addMimeType("music/crescendo", "mid");
		addMimeType("x-music/x-midi", "mid");
		addMimeType("application/x-midi", "midi");
		addMimeType("audio/midi", "midi");
		addMimeType("audio/x-mid", "midi");
		addMimeType("audio/x-midi", "midi");
		addMimeType("music/crescendo", "midi");
		addMimeType("x-music/x-midi", "midi");
		addMimeType("application/x-frame", "mif");
		addMimeType("application/x-mif", "mif");
		addMimeType("message/rfc822", "mime");
		addMimeType("www/mime", "mime");
		addMimeType("audio/x-vnd.audioexplosion.mjuicemediafile", "mjf");
		addMimeType("video/x-motion-jpeg", "mjpg");
		addMimeType("application/base64", "mm");
		addMimeType("application/x-meme", "mm");
		addMimeType("application/base64", "mme");
		addMimeType("audio/mod", "mod");
		addMimeType("audio/x-mod", "mod");
		addMimeType("video/quicktime", "moov");
		addMimeType("video/quicktime", "mov");
		addMimeType("video/x-sgi-movie", "movie");
		addMimeType("audio/mpeg", "mp2");
		addMimeType("audio/x-mpeg", "mp2");
		addMimeType("video/mpeg", "mp2");
		addMimeType("video/x-mpeg", "mp2");
		addMimeType("video/x-mpeq2a", "mp2");
		addMimeType("audio/mpeg3", "mp3");
		addMimeType("audio/x-mpeg-3", "mp3");
		addMimeType("video/mpeg", "mp3");
		addMimeType("video/x-mpeg", "mp3");
		addMimeType("audio/mpeg", "mpa");
		addMimeType("video/mpeg", "mpa");
		addMimeType("application/x-project", "mpc");
		addMimeType("video/mpeg", "mpe");
		addMimeType("video/mpeg", "mpeg");
		addMimeType("audio/mpeg", "mpg");
		addMimeType("video/mpeg", "mpg");
		addMimeType("audio/mpeg", "mpga");
		addMimeType("application/vnd.ms-project", "mpp");
		addMimeType("application/x-project", "mpt");
		addMimeType("application/x-project", "mpv");
		addMimeType("application/x-project", "mpx");
		addMimeType("application/marc", "mrc");
		addMimeType("application/x-troff-ms", "ms");
		addMimeType("video/x-sgi-movie", "mv");
		addMimeType("audio/make", "my");
		addMimeType("application/x-vnd.audioexplosion.mzz", "mzz");
		addMimeType("image/naplps", "nap");
		addMimeType("image/naplps", "naplps");
		addMimeType("application/x-netcdf", "nc");
		addMimeType("application/vnd.nokia.configuration-message", "ncm");
		addMimeType("image/x-niff", "nif");
		addMimeType("image/x-niff", "niff");
		addMimeType("application/x-mix-transfer", "nix");
		addMimeType("application/x-conference", "nsc");
		addMimeType("application/x-navidoc", "nvd");
		addMimeType("application/octet-stream", "o");
		addMimeType("application/oda", "oda");
		addMimeType("application/x-omc", "omc");
		addMimeType("application/x-omcdatamaker", "omcd");
		addMimeType("application/x-omcregerator", "omcr");
		addMimeType("text/x-pascal", "p");
		addMimeType("application/pkcs10", "p10");
		addMimeType("application/x-pkcs10", "p10");
		addMimeType("application/pkcs-12", "p12");
		addMimeType("application/x-pkcs12", "p12");
		addMimeType("application/x-pkcs7-signature", "p7a");
		addMimeType("application/pkcs7-mime", "p7c");
		addMimeType("application/x-pkcs7-mime", "p7c");
		addMimeType("application/pkcs7-mime", "p7m");
		addMimeType("application/x-pkcs7-mime", "p7m");
		addMimeType("application/x-pkcs7-certreqresp", "p7r");
		addMimeType("application/pkcs7-signature", "p7s");
		addMimeType("application/pro_eng", "part");
		addMimeType("text/pascal", "pas");
		addMimeType("image/x-portable-bitmap", "pbm");
		addMimeType("application/vnd.hp-pcl", "pcl");
		addMimeType("application/x-pcl", "pcl");
		addMimeType("image/x-pict", "pct");
		addMimeType("image/x-pcx", "pcx");
		addMimeType("chemical/x-pdb", "pdb");
		addMimeType("application/pdf", "pdf");
		addMimeType("audio/make", "pfunk");
		addMimeType("audio/make.my.funk", "pfunk");
		addMimeType("image/x-portable-graymap", "pgm");
		addMimeType("image/x-portable-greymap", "pgm");
		addMimeType("image/pict", "pic");
		addMimeType("image/pict", "pict");
		addMimeType("application/x-newton-compatible-pkg", "pkg");
		addMimeType("application/vnd.ms-pki.pko", "pko");
		addMimeType("text/plain", "pl");
		addMimeType("text/x-script.perl", "pl");
		addMimeType("application/x-pixclscript", "plx");
		addMimeType("image/x-xpixmap", "pm");
		addMimeType("text/x-script.perl-module", "pm");
		addMimeType("application/x-pagemaker", "pm4");
		addMimeType("application/x-pagemaker", "pm5");
		addMimeType("image/png", "png");
		addMimeType("application/x-portable-anymap", "pnm");
		addMimeType("image/x-portable-anymap", "pnm");
		addMimeType("application/mspowerpoint", "pot");
		addMimeType("application/vnd.ms-powerpoint", "pot");
		addMimeType("model/x-pov", "pov");
		addMimeType("application/vnd.ms-powerpoint", "ppa");
		addMimeType("image/x-portable-pixmap", "ppm");
		addMimeType("application/mspowerpoint", "pps");
		addMimeType("application/vnd.ms-powerpoint", "pps");
		addMimeType("application/mspowerpoint", "ppt");
		addMimeType("application/powerpoint", "ppt");
		addMimeType("application/vnd.ms-powerpoint", "ppt");
		addMimeType("application/x-mspowerpoint", "ppt");
		addMimeType("application/mspowerpoint", "ppz");
		addMimeType("application/x-freelance", "pre");
		addMimeType("application/pro_eng", "prt");
		addMimeType("application/postscript", "ps");
		addMimeType("application/octet-stream", "psd");
		addMimeType("paleovu/x-pv", "pvu");
		addMimeType("application/vnd.ms-powerpoint", "pwz");
		addMimeType("text/x-script.phyton", "py");
		addMimeType("application/x-bytecode.python", "pyc");
		addMimeType("audio/vnd.qcelp", "qcp");
		addMimeType("x-world/x-3dmf", "qd3");
		addMimeType("x-world/x-3dmf", "qd3d");
		addMimeType("image/x-quicktime", "qif");
		addMimeType("video/quicktime", "qt");
		addMimeType("video/x-qtc", "qtc");
		addMimeType("image/x-quicktime", "qti");
		addMimeType("image/x-quicktime", "qtif");
		addMimeType("audio/x-pn-realaudio", "ra");
		addMimeType("audio/x-pn-realaudio-plugin", "ra");
		addMimeType("audio/x-realaudio", "ra");
		addMimeType("audio/x-pn-realaudio", "ram");
		addMimeType("application/x-cmu-raster", "ras");
		addMimeType("image/cmu-raster", "ras");
		addMimeType("image/x-cmu-raster", "ras");
		addMimeType("image/cmu-raster", "rast");
		addMimeType("text/x-script.rexx", "rexx");
		addMimeType("image/vnd.rn-realflash", "rf");
		addMimeType("image/x-rgb", "rgb");
		addMimeType("application/vnd.rn-realmedia", "rm");
		addMimeType("audio/x-pn-realaudio", "rm");
		addMimeType("audio/mid", "rmi");
		addMimeType("audio/x-pn-realaudio", "rmm");
		addMimeType("audio/x-pn-realaudio", "rmp");
		addMimeType("audio/x-pn-realaudio-plugin", "rmp");
		addMimeType("application/ringing-tones", "rng");
		addMimeType("application/vnd.nokia.ringing-tone", "rng");
		addMimeType("application/vnd.rn-realplayer", "rnx");
		addMimeType("application/x-troff", "roff");
		addMimeType("image/vnd.rn-realpix", "rp");
		addMimeType("audio/x-pn-realaudio-plugin", "rpm");
		addMimeType("text/richtext", "rt");
		addMimeType("text/vnd.rn-realtext", "rt");
		addMimeType("application/rtf", "rtf");
		addMimeType("application/x-rtf", "rtf");
		addMimeType("text/richtext", "rtf");
		addMimeType("application/rtf", "rtx");
		addMimeType("text/richtext", "rtx");
		addMimeType("video/vnd.rn-realvideo", "rv");
		addMimeType("text/x-asm", "s");
		addMimeType("audio/s3m", "s3m");
		addMimeType("application/octet-stream", "saveme");
		addMimeType("application/x-tbook", "sbk");
		addMimeType("application/x-lotusscreencam", "scm");
		addMimeType("text/x-script.guile", "scm");
		addMimeType("text/x-script.scheme", "scm");
		addMimeType("video/x-scm", "scm");
		addMimeType("text/plain", "sdml");
		addMimeType("application/sdp", "sdp");
		addMimeType("application/x-sdp", "sdp");
		addMimeType("application/sounder", "sdr");
		addMimeType("application/sea", "sea");
		addMimeType("application/x-sea", "sea");
		addMimeType("application/set", "set");
		addMimeType("text/sgml", "sgm");
		addMimeType("text/x-sgml", "sgm");
		addMimeType("text/sgml", "sgml");
		addMimeType("text/x-sgml", "sgml");
		addMimeType("application/x-bsh", "sh");
		addMimeType("application/x-sh", "sh");
		addMimeType("application/x-shar", "sh");
		addMimeType("text/x-script.sh", "sh");
		addMimeType("application/x-bsh", "shar");
		addMimeType("application/x-shar", "shar");
		addMimeType("text/html", "shtml");
		addMimeType("text/x-server-parsed-html", "shtml");
		addMimeType("audio/x-psid", "sid");
		addMimeType("application/x-sit", "sit");
		addMimeType("application/x-stuffit", "sit");
		addMimeType("application/x-koan", "skd");
		addMimeType("application/x-koan", "skm");
		addMimeType("application/x-koan", "skp");
		addMimeType("application/x-koan", "skt");
		addMimeType("application/x-seelogo", "sl");
		addMimeType("application/smil", "smi");
		addMimeType("application/smil", "smil");
		addMimeType("audio/basic", "snd");
		addMimeType("audio/x-adpcm", "snd");
		addMimeType("application/solids", "sol");
		addMimeType("application/x-pkcs7-certificates", "spc");
		addMimeType("text/x-speech", "spc");
		addMimeType("application/futuresplash", "spl");
		addMimeType("application/x-sprite", "spr");
		addMimeType("application/x-sprite", "sprite");
		addMimeType("application/x-wais-source", "src");
		addMimeType("text/x-server-parsed-html", "ssi");
		addMimeType("application/streamingmedia", "ssm");
		addMimeType("application/vnd.ms-pki.certstore", "sst");
		addMimeType("application/step", "step");
		addMimeType("application/sla", "stl");
		addMimeType("application/vnd.ms-pki.stl", "stl");
		addMimeType("application/x-navistyle", "stl");
		addMimeType("application/step", "stp");
		addMimeType("application/x-sv4cpio", "sv4cpio");
		addMimeType("application/x-sv4crc", "sv4crc");
		addMimeType("image/vnd.dwg", "svf");
		addMimeType("image/x-dwg", "svf");
		addMimeType("application/x-world", "svr");
		addMimeType("x-world/x-svr", "svr");
		addMimeType("application/x-shockwave-flash", "swf");
		addMimeType("application/x-troff", "t");
		addMimeType("text/x-speech", "talk");
		addMimeType("application/x-tar", "tar");
		addMimeType("application/toolbook", "tbk");
		addMimeType("application/x-tbook", "tbk");
		addMimeType("application/x-tcl", "tcl");
		addMimeType("text/x-script.tcl", "tcl");
		addMimeType("text/x-script.tcsh", "tcsh");
		addMimeType("application/x-tex", "tex");
		addMimeType("application/x-texinfo", "texi");
		addMimeType("application/x-texinfo", "texinfo");
		addMimeType("application/plain", "text");
		addMimeType("text/plain", "text");
		addMimeType("application/gnutar", "tgz");
		addMimeType("application/x-compressed", "tgz");
		addMimeType("image/tiff", "tif");
		addMimeType("image/x-tiff", "tif");
		addMimeType("image/tiff", "tiff");
		addMimeType("image/x-tiff", "tiff");
		addMimeType("application/x-troff", "tr");
		addMimeType("audio/tsp-audio", "tsi");
		addMimeType("application/dsptype", "tsp");
		addMimeType("audio/tsplayer", "tsp");
		addMimeType("text/tab-separated-values", "tsv");
		addMimeType("image/florian", "turbot");
		addMimeType("text/plain", "txt");
		addMimeType("text/x-uil", "uil");
		addMimeType("text/uri-list", "uni");
		addMimeType("text/uri-list", "unis");
		addMimeType("application/i-deas", "unv");
		addMimeType("text/uri-list", "uri");
		addMimeType("text/uri-list", "uris");
		addMimeType("application/x-ustar", "ustar");
		addMimeType("multipart/x-ustar", "ustar");
		addMimeType("application/octet-stream", "uu");
		addMimeType("text/x-uuencode", "uu");
		addMimeType("text/x-uuencode", "uue");
		addMimeType("application/x-cdlink", "vcd");
		addMimeType("text/x-vcalendar", "vcs");
		addMimeType("application/vda", "vda");
		addMimeType("video/vdo", "vdo");
		addMimeType("application/groupwise", "vew");
		addMimeType("video/vivo", "viv");
		addMimeType("video/vnd.vivo", "viv");
		addMimeType("video/vivo", "vivo");
		addMimeType("video/vnd.vivo", "vivo");
		addMimeType("application/vocaltec-media-desc", "vmd");
		addMimeType("application/vocaltec-media-file", "vmf");
		addMimeType("audio/voc", "voc");
		addMimeType("audio/x-voc", "voc");
		addMimeType("video/vosaic", "vos");
		addMimeType("audio/voxware", "vox");
		addMimeType("audio/x-twinvq-plugin", "vqe");
		addMimeType("audio/x-twinvq", "vqf");
		addMimeType("audio/x-twinvq-plugin", "vql");
		addMimeType("application/x-vrml", "vrml");
		addMimeType("model/vrml", "vrml");
		addMimeType("x-world/x-vrml", "vrml");
		addMimeType("x-world/x-vrt", "vrt");
		addMimeType("application/x-visio", "vsd");
		addMimeType("application/x-visio", "vst");
		addMimeType("application/x-visio", "vsw");
		addMimeType("application/wordperfect6.0", "w60");
		addMimeType("application/wordperfect6.1", "w61");
		addMimeType("application/msword", "w6w");
		addMimeType("audio/wav", "wav");
		addMimeType("audio/x-wav", "wav");
		addMimeType("application/x-qpro", "wb1");
		addMimeType("image/vnd.wap.wbmp", "wbmp");
		addMimeType("application/vnd.xara", "web");
		addMimeType("application/msword", "wiz");
		addMimeType("application/x-123", "wk1");
		addMimeType("windows/metafile", "wmf");
		addMimeType("text/vnd.wap.wml", "wml");
		addMimeType("application/vnd.wap.wmlc", "wmlc");
		addMimeType("text/vnd.wap.wmlscript", "wmls");
		addMimeType("application/vnd.wap.wmlscriptc", "wmlsc");
		addMimeType("application/msword", "word");
		addMimeType("application/wordperfect", "wp");
		addMimeType("application/wordperfect", "wp5");
		addMimeType("application/wordperfect6.0", "wp5");
		addMimeType("application/wordperfect", "wp6");
		addMimeType("application/wordperfect", "wpd");
		addMimeType("application/x-wpwin", "wpd");
		addMimeType("application/x-lotus", "wq1");
		addMimeType("application/mswrite", "wri");
		addMimeType("application/x-wri", "wri");
		addMimeType("application/x-world", "wrl");
		addMimeType("model/vrml", "wrl");
		addMimeType("x-world/x-vrml", "wrl");
		addMimeType("model/vrml", "wrz");
		addMimeType("x-world/x-vrml", "wrz");
		addMimeType("text/scriplet", "wsc");
		addMimeType("application/x-wais-source", "wsrc");
		addMimeType("application/x-wintalk", "wtk");
		addMimeType("image/x-xbitmap", "xbm");
		addMimeType("image/x-xbm", "xbm");
		addMimeType("image/xbm", "xbm");
		addMimeType("video/x-amt-demorun", "xdr");
		addMimeType("xgl/drawing", "xgz");
		addMimeType("image/vnd.xiff", "xif");
		addMimeType("application/excel", "xl");
		addMimeType("application/excel", "xla");
		addMimeType("application/x-excel", "xla");
		addMimeType("application/x-msexcel", "xla");
		addMimeType("application/excel", "xlb");
		addMimeType("application/vnd.ms-excel", "xlb");
		addMimeType("application/x-excel", "xlb");
		addMimeType("application/excel", "xlc");
		addMimeType("application/vnd.ms-excel", "xlc");
		addMimeType("application/x-excel", "xlc");
		addMimeType("application/excel", "xld");
		addMimeType("application/x-excel", "xld");
		addMimeType("application/excel", "xlk");
		addMimeType("application/x-excel", "xlk");
		addMimeType("application/excel", "xll");
		addMimeType("application/vnd.ms-excel", "xll");
		addMimeType("application/x-excel", "xll");
		addMimeType("application/excel", "xlm");
		addMimeType("application/vnd.ms-excel", "xlm");
		addMimeType("application/x-excel", "xlm");
		addMimeType("application/excel", "xls");
		addMimeType("application/vnd.ms-excel", "xls");
		addMimeType("application/x-excel", "xls");
		addMimeType("application/x-msexcel", "xls");
		addMimeType("application/excel", "xlt");
		addMimeType("application/x-excel", "xlt");
		addMimeType("application/excel", "xlv");
		addMimeType("application/x-excel", "xlv");
		addMimeType("application/excel", "xlw");
		addMimeType("application/vnd.ms-excel", "xlw");
		addMimeType("application/x-excel", "xlw");
		addMimeType("application/x-msexcel", "xlw");
		addMimeType("audio/xm", "xm");
		addMimeType("application/xml", "xml");
		addMimeType("text/xml", "xml");
		addMimeType("xgl/movie", "xmz");
		addMimeType("application/x-vnd.ls-xpix", "xpix");
		addMimeType("image/x-xpixmap", "xpm");
		addMimeType("image/xpm", "xpm");
		addMimeType("image/png", "x-png");
		addMimeType("video/x-amt-showrun", "xsr");
		addMimeType("image/x-xwd", "xwd");
		addMimeType("image/x-xwindowdump", "xwd");
		addMimeType("chemical/x-pdb", "xyz");
		addMimeType("application/x-compress", "z");
		addMimeType("application/x-compressed", "z");
		addMimeType("application/x-compressed", "zip");
		addMimeType("application/x-zip-compressed", "zip");
		addMimeType("application/zip", "zip");
		addMimeType("multipart/x-zip", "zip");
		addMimeType("application/octet-stream", "zoo");
		addMimeType("text/x-script.zsh", "zsh");
	}
}
