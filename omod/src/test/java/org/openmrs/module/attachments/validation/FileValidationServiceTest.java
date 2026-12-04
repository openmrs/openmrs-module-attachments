package org.openmrs.module.attachments.validation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

import org.junit.Before;
import org.junit.Test;
import org.openmrs.module.attachments.AttachmentsContext;
import org.openmrs.module.attachments.validation.FileValidationService.ValidatedFile;
import org.openmrs.module.webservices.rest.web.response.IllegalRequestException;
import org.springframework.web.multipart.MultipartFile;

public class FileValidationServiceTest {

	private static final byte[] PDF_CONTENT = "%PDF-1.4\n".getBytes();

	private TestAttachmentsContext context;
	private FileValidationService validationService;

	@Before
	public void setUp() {
		context = new TestAttachmentsContext();
		validationService = new FileValidationService(context);
	}

	@Test
	public void validate_shouldReturnContentDetectedMimeAndSanitizedFilename() throws Exception {
		MultipartFile file = multipartFile("C:\\uploads\\report.PDF", PDF_CONTENT);

		ValidatedFile result = validationService.validate(file);

		assertEquals("report.PDF", result.getOriginalFilename());
		assertEquals("pdf", result.getExtension());
		assertEquals("application/pdf", result.getDetectedMimeType());
		assertEquals(PDF_CONTENT.length, result.getSize());
	}

	@Test(expected = IllegalRequestException.class)
	public void validate_shouldRejectExtensionOutsideAllowlist() throws Exception {
		validationService.validate(multipartFile("report.txt", PDF_CONTENT));
	}

	@Test(expected = IllegalRequestException.class)
	public void validate_shouldRejectExtensionAndContentMismatch() throws Exception {
		context.allowedExtensions = new String[]{"jpg"};
		validationService.validate(multipartFile("report.jpg", PDF_CONTENT));
	}

	@Test
	public void isMimeTypeCompatibleWithExtension_shouldAcceptCsvFromTikaRegistry() {
		assertTrue(validationService.isMimeTypeCompatibleWithExtension("text/csv", "csv"));
	}

	@Test
	public void isMimeTypeCompatibleWithExtension_shouldAcceptDocxFromTikaRegistry() {
		assertTrue(validationService.isMimeTypeCompatibleWithExtension(
				"application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"));
	}

	@Test
	public void isMimeTypeCompatibleWithExtension_shouldKeepLegacyRegisteredExtensions() {
		assertTrue(validationService.isMimeTypeCompatibleWithExtension("application/octet-stream", "dat"));
	}

	@Test
	public void validate_shouldAcceptAllowedCsvUsingTikaDetection() throws Exception {
		context.allowedExtensions = new String[]{"csv"};
		ValidatedFile result = validationService
				.validate(multipartFile("report.csv", "name,age\nAlice,30\n".getBytes()));

		assertEquals("csv", result.getExtension());
	}

	@Test(expected = IllegalRequestException.class)
	public void validate_shouldRejectFileExceedingConfiguredUploadLimit() throws Exception {
		context.maxUploadFileSize = 0.000001;
		validationService.validate(multipartFile("report.pdf", PDF_CONTENT));
	}

	private MultipartFile multipartFile(String filename, byte[] content) throws Exception {
		MultipartFile file = mock(MultipartFile.class);
		when(file.getOriginalFilename()).thenReturn(filename);
		when(file.getSize()).thenReturn((long) content.length);
		when(file.getInputStream()).thenReturn((InputStream) new ByteArrayInputStream(content));
		return file;
	}

	private static class TestAttachmentsContext extends AttachmentsContext {

		private String[] allowedExtensions = new String[]{"pdf"};

		private Double maxUploadFileSize = 1.0;

		@Override
		public String[] getAllowedFileExtensions() {
			return allowedExtensions;
		}

		@Override
		public Double getMaxUploadFileSize() {
			return maxUploadFileSize;
		}
	}
}
