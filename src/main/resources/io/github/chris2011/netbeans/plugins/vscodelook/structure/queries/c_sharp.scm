; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(namespace_declaration name: (_) @name) @namespace
(file_scoped_namespace_declaration name: (_) @name) @namespace
(class_declaration name: (_) @name) @class
(record_declaration name: (_) @name) @class
(struct_declaration name: (_) @name) @struct
(interface_declaration name: (_) @name) @interface
(enum_declaration name: (_) @name) @enum
(enum_member_declaration name: (_) @name) @member
(delegate_declaration type: (_) @returns name: (_) @name parameters: (_) @params) @type
(constructor_declaration name: (_) @name parameters: (_) @params) @constructor
(method_declaration returns: (_) @returns name: (_) @name parameters: (_) @params) @method
(local_function_statement type: (_) @returns name: (_) @name parameters: (_) @params) @function
(property_declaration type: (_) @returns name: (_) @name) @property
(event_field_declaration (variable_declaration type: (_) @returns (variable_declarator name: (_) @name))) @property
(field_declaration (variable_declaration type: (_) @returns (variable_declarator name: (_) @name))) @field
