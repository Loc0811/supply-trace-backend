package com.supplytrace.modules.certification.application;

import tools.jackson.databind.JsonNode;

public interface PdfExtractorClient {
  JsonNode extract(byte[] pdf);
}
