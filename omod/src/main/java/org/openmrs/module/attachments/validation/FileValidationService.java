package org.openmrs.module.attachments.validation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.apache.tika.Tika;
import org.apache.tika.mime.MimeType;
import org.apache.tika.mime.MimeTypeException;
import org.apache.tika.mime.MimeTypes;
import org.openmrs.api.APIException;
import org.openmrs.module.attachments.AttachmentsConstants;
import org.openmrs.module.attachments.AttachmentsContext;
import org.openmrs.module.webservices.rest.web.response.IllegalRequestException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component(AttachmentsConstants.COMPONENT_FILE_VALIDATION_SERVICE)
public class FileValidationService {

	private static final long BYTES_PER_MEGABYTE = 1024L * 1024L;

	private final Log log = LogFactory.getLog(getClass());

	private final AttachmentsContext context;

	public FileValidationService(AttachmentsContext context) {
		this.context = context;
	}

	/**
	 * Validates configured extension allowlisting, upload size, detected content
	 * type, and the extension/content association.
	 *
	 * @param file
	 *            uploaded multipart file
	 * @return validated file metadata for the upload flow
	 * @throws APIException
	 *             when the file is invalid or cannot be inspected
	 */
	public ValidatedFile validate(MultipartFile file) {
		if (file == null) {
			throw new IllegalRequestException("An attachment file is required.");
		}

		String originalFilename = sanitizeFilename(file.getOriginalFilename());
		String extension = getExtension(originalFilename);
		validateExtension(extension);
		validateSize(file.getSize());

		final String detectedMimeType;
		try (InputStream inputStream = file.getInputStream()) {
			detectedMimeType = new Tika().detect(inputStream, originalFilename);
		} catch (IOException e) {
			log.error("Unable to inspect uploaded attachment content.", e);
			throw new APIException("Unable to inspect the uploaded attachment content.", e);
		}

		if (!isMimeTypeCompatibleWithExtension(detectedMimeType, extension)) {
			throw new IllegalRequestException("The detected content type " + detectedMimeType
					+ " is not compatible with the ." + extension + " extension.");
		}

		return new ValidatedFile(originalFilename, extension, detectedMimeType, file.getSize());
	}

	boolean isMimeTypeCompatibleWithExtension(String mimeType, String extension) {
		try {
			MimeType detectedType = MimeTypes.getDefaultMimeTypes().forName(mimeType);
			List<String> registeredExtensions = detectedType.getExtensions();
			for (String registeredExtension : registeredExtensions) {
				if (extension.equals(normalizeExtension(registeredExtension))) {
					return true;
				}
			}
			return AttachmentsContext.isMimeTypeCompatibleWithExtension(mimeType, extension);
		} catch (MimeTypeException e) {
			log.error("Unable to resolve detected attachment MIME type: " + mimeType, e);
			throw new APIException("Unable to resolve the detected attachment MIME type.", e);
		}
	}

	private void validateExtension(String extension) {
		String[] allowedExtensions = context.getAllowedFileExtensions();
		if (allowedExtensions == null || allowedExtensions.length == 0) {
			throw new APIException("No attachment file extensions are configured as allowed.");
		}

		for (String allowedExtension : allowedExtensions) {
			if (extension.equals(normalizeExtension(allowedExtension))) {
				return;
			}
		}
		throw new IllegalRequestException("The ." + extension + " file extension is not allowed.");
	}

	private void validateSize(long fileSize) {
		Double maxUploadFileSize = context.getMaxUploadFileSize();
		if (maxUploadFileSize == null || !Double.isFinite(maxUploadFileSize) || maxUploadFileSize <= 0) {
			throw new APIException("The maximum attachment upload size is not configured correctly.");
		}

		double maxBytes = maxUploadFileSize * BYTES_PER_MEGABYTE;
		if (!Double.isFinite(maxBytes) || fileSize < 0 || fileSize > maxBytes) {
			throw new IllegalRequestException("The attachment exceeds the maximum upload size.");
		}
	}

	private String sanitizeFilename(String filename) {
		if (filename == null || filename.trim().isEmpty()) {
			throw new IllegalRequestException("The attachment filename is required.");
		}

		try {
			Path filenamePath = Paths.get(filename.replace('\\', '/')).getFileName();
			if (filenamePath == null || filenamePath.toString().trim().isEmpty()) {
				throw new IllegalRequestException("The attachment filename is invalid.");
			}
			return filenamePath.toString();
		} catch (InvalidPathException e) {
			log.error("Unable to parse uploaded attachment filename.", e);
			throw new APIException("The attachment filename is invalid.", e);
		}
	}

	private String getExtension(String filename) {
		int dotIndex = filename.lastIndexOf('.');
		if (dotIndex <= 0 || dotIndex == filename.length() - 1) {
			throw new IllegalRequestException("The attachment filename must have a file extension.");
		}
		return filename.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
	}

	private String normalizeExtension(String extension) {
		if (extension == null) {
			return "";
		}
		String normalized = extension.trim().toLowerCase(Locale.ROOT);
		return normalized.startsWith(".") ? normalized.substring(1) : normalized;
	}

	public static final class ValidatedFile {

		private final String originalFilename;
		private final String extension;
		private final String detectedMimeType;
		private final long size;

		private ValidatedFile(String originalFilename, String extension, String detectedMimeType, long size) {
			this.originalFilename = originalFilename;
			this.extension = extension;
			this.detectedMimeType = detectedMimeType;
			this.size = size;
		}

		public String getOriginalFilename() {
			return originalFilename;
		}

		public String getExtension() {
			return extension;
		}

		public String getDetectedMimeType() {
			return detectedMimeType;
		}

		public long getSize() {
			return size;
		}
	}
}
