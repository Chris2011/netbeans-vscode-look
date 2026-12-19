; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(element [(start_tag (tag_name) @name (attribute (attribute_name) @a (quoted_attribute_value (attribute_value) @id)))
          (self_closing_tag (tag_name) @name (attribute (attribute_name) @a (quoted_attribute_value (attribute_value) @id)))] (#eq? @a "id")) @element
(element [(start_tag (tag_name) @name) (self_closing_tag (tag_name) @name)]) @element
(script_element (start_tag (tag_name) @name)) @element
(style_element (start_tag (tag_name) @name)) @element
(template_element (start_tag (tag_name) @name)) @element
(script_element (raw_text) @inject.typescript)
(style_element (raw_text) @inject.css)
