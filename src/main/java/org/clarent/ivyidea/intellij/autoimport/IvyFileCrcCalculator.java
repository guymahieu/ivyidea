/*
 * Copyright 2010 Guy Mahieu
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.clarent.ivyidea.intellij.autoimport;

import com.intellij.lexer.Lexer;
import com.intellij.lexer.XmlLexer;
import com.intellij.openapi.externalSystem.model.ProjectSystemId;
import com.intellij.openapi.externalSystem.util.ExternalSystemCrcCalculator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectManager;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.TokenType;
import com.intellij.psi.tree.IElementType;
import com.intellij.psi.tree.TokenSet;
import com.intellij.psi.xml.XmlTokenType;
import org.clarent.ivyidea.intellij.IntellijUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.zip.CRC32;

/**
 * Calculates the checksums with which IntelliJ decides whether an ivy file changed, and so whether the modules need to
 * be resolved again. Besides comments and whitespace, which IntelliJ ignores in any file, this ignores the parts of an
 * ivy file that Ivy only uses as documentation: the description, author and license of the module, and the
 * {@code description} attributes, like the ones of the configurations. Other files, like the Ivy settings files, get
 * the default checksum.
 */
public class IvyFileCrcCalculator implements ExternalSystemCrcCalculator {

    private static final Set<String> IGNORED_ELEMENTS = Set.of("description", "ivyauthor", "license");
    private static final String IGNORED_ATTRIBUTE = "description";
    private static final TokenSet IGNORED_TOKENS = TokenSet.orSet(XmlTokenType.COMMENTS, TokenSet.create(
            TokenType.WHITE_SPACE, XmlTokenType.XML_WHITE_SPACE, XmlTokenType.XML_REAL_WHITE_SPACE, XmlTokenType.TAG_WHITE_SPACE));

    @Override
    public boolean isApplicable(@NotNull ProjectSystemId systemId, @NotNull VirtualFile file) {
        if (!IvyIdeaProjectAware.SYSTEM_ID.equals(systemId)) {
            return false;
        }
        // IntelliJ doesn't say for which project, and other files get the default checksum
        for (Project project : ProjectManager.getInstance().getOpenProjects()) {
            if (IntellijUtils.findModuleOfIvyFile(file, project) != null) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    @Override
    public Long calculateCrc(@NotNull Project project, @NotNull VirtualFile file, @NotNull CharSequence fileText) {
        return calculateCrc(fileText);
    }

    private static final class Token {
        final IElementType type;
        final String text;

        Token(IElementType type, String text) {
            this.type = type;
            this.text = text;
        }

        boolean is(IElementType type, String text) {
            return this.type == type && this.text.equals(text);
        }
    }

    /**
     * Returns the checksum of the given ivy file content.
     */
    static long calculateCrc(CharSequence ivyFileText) {
        final List<Token> tokens = tokenize(ivyFileText);
        final CRC32 crc = new CRC32();
        int i = 0;
        while (i < tokens.size()) {
            final Token token = tokens.get(i);
            final Token next = i + 1 < tokens.size() ? tokens.get(i + 1) : null;
            if (token.type == XmlTokenType.XML_START_TAG_START && next != null && next.type == XmlTokenType.XML_NAME
                    && IGNORED_ELEMENTS.contains(next.text)) {
                i = skipElement(tokens, i);
            } else if (token.is(XmlTokenType.XML_NAME, IGNORED_ATTRIBUTE) && next != null && next.type == XmlTokenType.XML_EQ) {
                i = skipAttribute(tokens, i);
            } else {
                crc.update(token.type.toString().getBytes(StandardCharsets.UTF_8));
                crc.update(token.text.getBytes(StandardCharsets.UTF_8));
                i++;
            }
        }
        return crc.getValue();
    }

    /**
     * Returns the tokens of the given XML, without comments and whitespace.
     */
    private static List<Token> tokenize(CharSequence text) {
        final List<Token> tokens = new ArrayList<>();
        final Lexer lexer = new XmlLexer();
        lexer.start(text);
        while (lexer.getTokenType() != null) {
            ProgressManager.checkCanceled();
            if (!IGNORED_TOKENS.contains(lexer.getTokenType())) {
                tokens.add(new Token(lexer.getTokenType(), text.subSequence(lexer.getTokenStart(), lexer.getTokenEnd()).toString()));
            }
            lexer.advance();
        }
        return tokens;
    }

    /**
     * Returns the index of the token after the element that starts at the given index, including its content and its
     * end tag.
     */
    private static int skipElement(List<Token> tokens, int start) {
        final String name = tokens.get(start + 1).text;
        int i = start + 2;
        // the rest of the start tag
        while (i < tokens.size() && tokens.get(i).type != XmlTokenType.XML_TAG_END
                && tokens.get(i).type != XmlTokenType.XML_EMPTY_ELEMENT_END) {
            i++;
        }
        if (i >= tokens.size() || tokens.get(i).type == XmlTokenType.XML_EMPTY_ELEMENT_END) {
            return i + 1;
        }
        // the content, up to the matching end tag
        int nested = 0;
        for (i++; i + 1 < tokens.size(); i++) {
            final Token token = tokens.get(i);
            if (!tokens.get(i + 1).is(XmlTokenType.XML_NAME, name)) {
                continue;
            }
            if (token.type == XmlTokenType.XML_START_TAG_START) {
                nested++;
            } else if (token.type == XmlTokenType.XML_END_TAG_START) {
                if (nested == 0) {
                    i += 2;
                    while (i < tokens.size() && tokens.get(i).type != XmlTokenType.XML_TAG_END) {
                        i++;
                    }
                    return i + 1;
                }
                nested--;
            }
        }
        return tokens.size();
    }

    /**
     * Returns the index of the token after the attribute whose name is at the given index.
     */
    private static int skipAttribute(List<Token> tokens, int start) {
        int i = start + 2; // the name and the equals sign
        if (i < tokens.size() && tokens.get(i).type == XmlTokenType.XML_ATTRIBUTE_VALUE_START_DELIMITER) {
            while (i < tokens.size() && tokens.get(i).type != XmlTokenType.XML_ATTRIBUTE_VALUE_END_DELIMITER) {
                i++;
            }
            i++;
        }
        return i;
    }
}
