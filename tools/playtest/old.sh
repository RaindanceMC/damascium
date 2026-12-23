# To be sourced: Mesa and LWJGL hide everything that came after OpenGL 3.3, so whoever calls it anyway ends the game
newer="direct_state_access buffer_storage compute_shader shader_storage_buffer_object multi_draw_indirect draw_indirect base_instance clear_buffer_object clear_texture
	shader_image_load_store vertex_attrib_binding texture_storage copy_image indirect_parameters sparse_buffer program_interface_query separate_shader_objects get_program_binary
	invalidate_subdata multi_bind texture_view gpu_shader5 shading_language_packing shading_language_420pack"
export MESA_GL_VERSION_OVERRIDE=3.3 MESA_GLSL_VERSION_OVERRIDE=330 MESA_EXTENSION_OVERRIDE
MESA_EXTENSION_OVERRIDE=$(printf -- '-GL_ARB_%s ' $newer)
OLD_LWJGL="-Dorg.lwjgl.opengl.maxVersion=3.3 -Dorg.lwjgl.opengl.extensionFilter=$(printf 'GL_ARB_%s,' $newer)GL_EXT_direct_state_access"
