; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(class_declaration "interface" name: (_) @name) @interface
(class_declaration name: (_) @name (enum_class_body)) @enum
(class_declaration name: (_) @name) @class
(object_declaration name: (_) @name) @class
(companion_object name: (_)? @name) @class
(enum_entry (identifier) @name) @member
(function_declaration name: (_) @name (function_value_parameters) @params . ":" . (_) @returns) @function
(function_declaration name: (_) @name (function_value_parameters) @params) @function
(source_file (property_declaration (variable_declaration (identifier) @name)) @property)
(class_body (property_declaration (variable_declaration (identifier) @name)) @property)
(type_alias type: (_) @name) @type
