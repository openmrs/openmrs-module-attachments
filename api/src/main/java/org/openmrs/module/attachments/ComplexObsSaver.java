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

import net.coobird.thumbnailator.Thumbnails;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.openmrs.ConceptComplex;
import org.openmrs.Encounter;
import org.openmrs.Obs;
import org.openmrs.Person;
import org.openmrs.Visit;
import org.openmrs.module.attachments.AttachmentsConstants.ContentFamily;
import org.openmrs.module.attachments.obs.ComplexDataHelper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;

import static org.openmrs.module.attachments.AttachmentsContext.getCompressionRatio;

import java.io.IOException;
import java.util.Date;
import java.util.regex.Pattern;

@Component(AttachmentsConstants.COMPONENT_COMPLEXOBS_SAVER)
public class ComplexObsSaver {

	protected final Log log = LogFactory.getLog(getClass());

	@Autowired
	@Qualifier(AttachmentsConstants.COMPONENT_ATT_CONTEXT)
	protected AttachmentsContext context;

	@Autowired
	@Qualifier(AttachmentsConstants.COMPONENT_COMPLEXDATA_HELPER)
	protected ComplexDataHelper complexDataHelper;

	protected Obs prepareComplexObs(Visit visit, Person person, Encounter encounter, String fileCaption,
			String formFieldNamespace, String formFieldPath, ConceptComplex conceptComplex) {
		Obs obs = new Obs(person, conceptComplex,
				visit == null || visit.getStopDatetime() == null ? new Date() : visit.getStopDatetime(),
				encounter != null ? encounter.getLocation() : null);
		obs.setEncounter(encounter); // may be null
		obs.setComment(fileCaption);
		if (StringUtils.isNotBlank(formFieldNamespace) && StringUtils.isNotBlank(formFieldPath)) {
			obs.setFormField(formFieldNamespace, formFieldPath);
		}
		return obs;
	}

	public Obs saveImageAttachment(Visit visit, Person person, Encounter encounter, String fileCaption,
			MultipartFile multipartFile, String instructions, String formFieldNamespace, String formFieldPath)
			throws IOException {
		return saveImageAttachment(visit, person, encounter, fileCaption, multipartFile, instructions,
				formFieldNamespace, formFieldPath, multipartFile.getOriginalFilename(), multipartFile.getContentType());
	}

	public Obs saveImageAttachment(Visit visit, Person person, Encounter encounter, String fileCaption,
			MultipartFile multipartFile, String instructions, String formFieldNamespace, String formFieldPath,
			String originalFilename, String mimeType) throws IOException {

		ConceptComplex conceptComplex = context.getConceptComplex(ContentFamily.IMAGE);
		Obs obs = prepareComplexObs(visit, person, encounter, fileCaption, formFieldNamespace, formFieldPath,
				conceptComplex);

		Object image = multipartFile.getInputStream();
		double compressionRatio = getCompressionRatio(multipartFile.getSize(),
				1000000 * context.getMaxStorageFileSize());
		if (compressionRatio < 1) {
			image = Thumbnails.of(ImageIO.read(multipartFile.getInputStream())).scale(compressionRatio)
					.asBufferedImage();
		}
		obs.setComplexData(complexDataHelper
				.build(instructions, replacePipeCharactersInFilenameWithUnderscores(originalFilename), image, mimeType)
				.asComplexData());
		obs = context.getObsService().saveObs(obs, getClass().toString());
		return obs;
	}

	public Obs saveOtherAttachment(Visit visit, Person person, Encounter encounter, String fileCaption,
			MultipartFile multipartFile, String instructions, String formFieldNamespace, String formFieldPath)
			throws IOException {
		return saveOtherAttachment(visit, person, encounter, fileCaption, multipartFile, instructions,
				formFieldNamespace, formFieldPath, multipartFile.getOriginalFilename(), multipartFile.getContentType());
	}

	public Obs saveOtherAttachment(Visit visit, Person person, Encounter encounter, String fileCaption,
			MultipartFile multipartFile, String instructions, String formFieldNamespace, String formFieldPath,
			String originalFilename, String mimeType) throws IOException {
		ConceptComplex conceptComplex = context.getConceptComplex(ContentFamily.OTHER);
		Obs obs = prepareComplexObs(visit, person, encounter, fileCaption, formFieldNamespace, formFieldPath,
				conceptComplex);

		obs.setComplexData(
				complexDataHelper.build(instructions, replacePipeCharactersInFilenameWithUnderscores(originalFilename),
						multipartFile.getBytes(), mimeType).asComplexData());
		obs = context.getObsService().saveObs(obs, getClass().toString());
		return obs;
	}

	// since we use | as a separator in filenames, we need to replace it with _
	private String replacePipeCharactersInFilenameWithUnderscores(String filename) {
		return filename != null ? filename.replaceAll(Pattern.quote("|"), "_") : null;
	}
}
