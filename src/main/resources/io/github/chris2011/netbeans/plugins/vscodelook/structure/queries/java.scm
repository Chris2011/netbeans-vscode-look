; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(package_declaration (_) @name) @namespace
(class_declaration name: (_) @name) @class
(record_declaration name: (_) @name parameters: (_) @params) @class
(interface_declaration name: (_) @name) @interface
(annotation_type_declaration name: (_) @name) @interface
(enum_declaration name: (_) @name) @enum
(enum_constant name: (_) @name) @member
(constructor_declaration name: (_) @name parameters: (_) @params) @constructor
(compact_constructor_declaration name: (_) @name) @constructor
(method_declaration type: (_) @returns name: (_) @name parameters: (_) @params) @method
(annotation_type_element_declaration type: (_) @returns name: (_) @name) @method
(field_declaration type: (_) @returns declarator: (variable_declarator name: (_) @name)) @field
(constant_declaration type: (_) @returns declarator: (variable_declarator name: (_) @name)) @constant
