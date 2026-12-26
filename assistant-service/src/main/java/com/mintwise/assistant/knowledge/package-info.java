/**
 * Knowledge base: reads the official documents listed in corpus/sources.yaml and cuts them into chunks.
 * <p>
 * infra finds and cleans the text (PDFBox, jsoup), domain cuts it (Chunker). Storing and embedding the
 * chunks, and the api package, come in task A4; see docs/lld-assistant.md, Sections 3 to 5.
 */
package com.mintwise.assistant.knowledge;
