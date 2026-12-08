/* SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
 * SPDX-License-Identifier: MPL-2.0 */
/* The computer's APIs for C programs. See "help c" for a full list. */
#ifndef _CC_H
#define _CC_H
#include <stdbool.h>
#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

#define COLOR_WHITE 0x1
#define COLOR_ORANGE 0x2
#define COLOR_MAGENTA 0x4
#define COLOR_LIGHT_BLUE 0x8
#define COLOR_YELLOW 0x10
#define COLOR_LIME 0x20
#define COLOR_PINK 0x40
#define COLOR_GRAY 0x80
#define COLOR_LIGHT_GRAY 0x100
#define COLOR_CYAN 0x200
#define COLOR_PURPLE 0x400
#define COLOR_BLUE 0x800
#define COLOR_BROWN 0x1000
#define COLOR_GREEN 0x2000
#define COLOR_RED 0x4000
#define COLOR_BLACK 0x8000
#define COLOUR_WHITE COLOR_WHITE
#define COLOUR_ORANGE COLOR_ORANGE
#define COLOUR_MAGENTA COLOR_MAGENTA
#define COLOUR_LIGHT_BLUE COLOR_LIGHT_BLUE
#define COLOUR_YELLOW COLOR_YELLOW
#define COLOUR_LIME COLOR_LIME
#define COLOUR_PINK COLOR_PINK
#define COLOUR_GREY COLOR_GRAY
#define COLOUR_GRAY COLOR_GRAY
#define COLOUR_LIGHT_GREY COLOR_LIGHT_GRAY
#define COLOUR_LIGHT_GRAY COLOR_LIGHT_GRAY
#define COLOUR_CYAN COLOR_CYAN
#define COLOUR_PURPLE COLOR_PURPLE
#define COLOUR_BLUE COLOR_BLUE
#define COLOUR_BROWN COLOR_BROWN
#define COLOUR_GREEN COLOR_GREEN
#define COLOUR_RED COLOR_RED
#define COLOUR_BLACK COLOR_BLACK

typedef enum cc_type { CC_NIL = 0, CC_BOOL = 1, CC_NUMBER = 2, CC_STRING = 3, CC_TABLE = 4, CC_FUNCTION = 5 } cc_type;
typedef struct cc_value {
    cc_type type;
    bool b;
    double n;
    const char *s;
    int ref;
} cc_value;

cc_value cc_nil(void);
cc_value cc_bool(bool b);
cc_value cc_number(double n);
cc_value cc_string(const char *s);
cc_value cc_new_table(void);
int cc_lua_call(const char *function, int argc, const cc_value *argv, cc_value *results, int max_results);
int cc_method_call(cc_value object, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
int cc_call_value(cc_value function, int argc, const cc_value *argv, cc_value *results, int max_results);
cc_value cc_get_global(const char *name);
cc_value cc_get_field(cc_value table, const char *key);
cc_value cc_get_index(cc_value table, int index);
void cc_set_field(cc_value table, const char *key, cc_value value);
void cc_set_index(cc_value table, int index, cc_value value);
int cc_len(cc_value table);
int cc_next(cc_value table, cc_value *key, cc_value *value);
void cc_release(cc_value value);
int cc_lua_eval(const char *code, cc_value *results, int max_results);

void term_write(const char *text);
void term_blit(const char *text, const char *text_colors, const char *background_colors);
void term_clear(void);
void term_clear_line(void);
void term_set_cursor_pos(int x, int y);
void term_get_cursor_pos(int *x, int *y);
void term_get_size(int *width, int *height);
void term_set_cursor_blink(bool blink);
bool term_get_cursor_blink(void);
void term_set_text_color(int color);
void term_set_background_color(int color);
int term_get_text_color(void);
int term_get_background_color(void);
bool term_is_color(void);
void term_scroll(int lines);
void term_set_palette_color(int color, double r, double g, double b);
#define term_set_text_colour term_set_text_color
#define term_set_background_colour term_set_background_color
#define term_get_text_colour term_get_text_color
#define term_get_background_colour term_get_background_color
#define term_is_colour term_is_color
#define term_set_palette_colour term_set_palette_color

int os_get_computer_id(void);
bool os_get_computer_label(char *buffer, size_t size);
void os_set_computer_label(const char *label);
double os_clock(void);
double os_time(void);
int os_day(void);
long long os_epoch(void);
void os_sleep(double seconds);
int os_start_timer(double seconds);
void os_cancel_timer(int id);
int os_set_alarm(double time);
void os_cancel_alarm(int id);
void os_queue_event(const char *name);
void os_shutdown(void);
void os_reboot(void);
const char *os_version(void);

typedef struct cc_particle {
    double px, py, pz, energy;
    char name[32];
} cc_particle;
typedef struct cc_collision {
    double energy;
    int particle_count;
    bool consumed;
    char kind[16];
    char product[64];
    cc_particle particles[16];
} cc_collision;

typedef struct cc_event {
    char name[32];
    int argc;
    cc_value argv[12];
    cc_value message;
    double distance;
    int x, y, key, button, direction, id, sender, channel, reply_channel;
    bool held, success, has_distance;
    char ch;
    char side[64];
    char protocol[64];
    char text[512];
    cc_collision result;
    long long fuel;
    char reason[64];
    char player[64];
    bool wearing;
    double damage;
    int made;
} cc_event;
int os_pull_event(char *name, size_t size);
int os_pull_event_filter(const char *filter, char *name, size_t size);
int os_pull_event_raw(char *name, size_t size);
cc_event os_wait_event(const char *filter);
cc_event os_wait_event_raw(const char *filter);
void os_pull_event_typed(cc_event *ev);
void os_pull_event_typed_filter(cc_event *ev, const char *filter);
void os_pull_event_typed_raw(cc_event *ev);
int cc_event_count(void);
cc_type cc_event_type(int index);
double cc_event_number(int index);
int cc_event_int(int index);
bool cc_event_bool(int index);
const char *cc_event_string(int index);

const char *keys_get_name(int code);

void redstone_set_output(const char *side, bool on);
bool redstone_get_output(const char *side);
bool redstone_get_input(const char *side);
void redstone_set_analog_output(const char *side, int strength);
int redstone_get_analog_output(const char *side);
int redstone_get_analog_input(const char *side);
void redstone_set_bundled_output(const char *side, int colors);
int redstone_get_bundled_output(const char *side);
int redstone_get_bundled_input(const char *side);
bool redstone_test_bundled_input(const char *side, int color);

bool peripheral_is_present(const char *side);
bool peripheral_get_type(const char *side, char *buffer, size_t size);
cc_value peripheral_wrap(const char *side);
cc_value peripheral_find(const char *type);
int peripheral_get_names(char names[][32], int max);

void rednet_open(const char *side);
void rednet_close(const char *side);
bool rednet_is_open(const char *side);
bool rednet_send(int id, const char *message, const char *protocol);
void rednet_broadcast(const char *message, const char *protocol);
int rednet_receive(const char *protocol, double timeout, char *buffer, size_t size);
void rednet_host(const char *protocol, const char *hostname);
int rednet_lookup(const char *protocol, const char *hostname);

bool turtle_forward(void);
bool turtle_back(void);
bool turtle_up(void);
bool turtle_down(void);
bool turtle_turn_left(void);
bool turtle_turn_right(void);
bool turtle_dig(void);
bool turtle_dig_up(void);
bool turtle_dig_down(void);
bool turtle_place(void);
bool turtle_place_up(void);
bool turtle_place_down(void);
bool turtle_detect(void);
bool turtle_detect_up(void);
bool turtle_detect_down(void);
bool turtle_compare(void);
bool turtle_compare_up(void);
bool turtle_compare_down(void);
bool turtle_attack(void);
bool turtle_attack_up(void);
bool turtle_attack_down(void);
bool turtle_drop(int count);
bool turtle_drop_up(int count);
bool turtle_drop_down(int count);
bool turtle_suck(int count);
bool turtle_suck_up(int count);
bool turtle_suck_down(int count);
bool turtle_select(int slot);
int turtle_get_selected_slot(void);
int turtle_get_item_count(int slot);
int turtle_get_item_space(int slot);
bool turtle_get_item_name(int slot, char *buffer, size_t size);
bool turtle_transfer_to(int slot, int count);
int turtle_get_fuel_level(void);
int turtle_get_fuel_limit(void);
bool turtle_refuel(int count);
bool turtle_equip_left(void);
bool turtle_equip_right(void);
bool turtle_craft(int limit);
bool turtle_inspect(char *name, size_t size);
bool turtle_inspect_up(char *name, size_t size);
bool turtle_inspect_down(char *name, size_t size);

bool fs_exists(const char *path);
bool fs_is_dir(const char *path);
bool fs_is_read_only(const char *path);
bool fs_make_dir(const char *path);
bool fs_delete(const char *path);
bool fs_copy(const char *from, const char *to);
bool fs_move(const char *from, const char *to);
long long fs_get_size(const char *path);
long long fs_get_free_space(const char *path);
int fs_list(const char *path, char names[][64], int max);

bool gps_locate(double timeout, double *x, double *y, double *z);

bool shell_run(const char *command);
const char *shell_dir(void);

typedef struct cc_monitor { char name[64]; } cc_monitor;
bool monitor_find(cc_monitor *out);
int monitor_find_all(cc_monitor *out, int max);
bool monitor_wrap(cc_monitor *out, const char *name);
const char *monitor_name(const cc_monitor *d);
int monitor_call(const cc_monitor *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_holoprojector { char name[64]; } cc_holoprojector;
bool holoprojector_find(cc_holoprojector *out);
int holoprojector_find_all(cc_holoprojector *out, int max);
bool holoprojector_wrap(cc_holoprojector *out, const char *name);
const char *holoprojector_name(const cc_holoprojector *d);
int holoprojector_call(const cc_holoprojector *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_printer { char name[64]; } cc_printer;
bool printer_find(cc_printer *out);
int printer_find_all(cc_printer *out, int max);
bool printer_wrap(cc_printer *out, const char *name);
const char *printer_name(const cc_printer *d);
int printer_call(const cc_printer *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_speaker { char name[64]; } cc_speaker;
bool speaker_find(cc_speaker *out);
int speaker_find_all(cc_speaker *out, int max);
bool speaker_wrap(cc_speaker *out, const char *name);
const char *speaker_name(const cc_speaker *d);
int speaker_call(const cc_speaker *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_drive { char name[64]; } cc_drive;
bool drive_find(cc_drive *out);
int drive_find_all(cc_drive *out, int max);
bool drive_wrap(cc_drive *out, const char *name);
const char *drive_name(const cc_drive *d);
int drive_call(const cc_drive *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_modem { char name[64]; } cc_modem;
bool modem_find(cc_modem *out);
int modem_find_all(cc_modem *out, int max);
bool modem_wrap(cc_modem *out, const char *name);
const char *modem_name(const cc_modem *d);
int modem_call(const cc_modem *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_redstone_relay { char name[64]; } cc_redstone_relay;
bool redstone_relay_find(cc_redstone_relay *out);
int redstone_relay_find_all(cc_redstone_relay *out, int max);
bool redstone_relay_wrap(cc_redstone_relay *out, const char *name);
const char *redstone_relay_name(const cc_redstone_relay *d);
int redstone_relay_call(const cc_redstone_relay *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_computer { char name[64]; } cc_computer;
bool computer_find(cc_computer *out);
int computer_find_all(cc_computer *out, int max);
bool computer_wrap(cc_computer *out, const char *name);
const char *computer_name(const cc_computer *d);
int computer_call(const cc_computer *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_command_block { char name[64]; } cc_command_block;
bool command_block_find(cc_command_block *out);
int command_block_find_all(cc_command_block *out, int max);
bool command_block_wrap(cc_command_block *out, const char *name);
const char *command_block_name(const cc_command_block *d);
int command_block_call(const cc_command_block *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_quantum_relay { char name[64]; } cc_quantum_relay;
bool quantum_relay_find(cc_quantum_relay *out);
int quantum_relay_find_all(cc_quantum_relay *out, int max);
bool quantum_relay_wrap(cc_quantum_relay *out, const char *name);
const char *quantum_relay_name(const cc_quantum_relay *d);
int quantum_relay_call(const cc_quantum_relay *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_workbench { char name[64]; } cc_workbench;
bool workbench_find(cc_workbench *out);
int workbench_find_all(cc_workbench *out, int max);
bool workbench_wrap(cc_workbench *out, const char *name);
const char *workbench_name(const cc_workbench *d);
int workbench_call(const cc_workbench *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_inventory { char name[64]; } cc_inventory;
bool inventory_find(cc_inventory *out);
int inventory_find_all(cc_inventory *out, int max);
bool inventory_wrap(cc_inventory *out, const char *name);
const char *inventory_name(const cc_inventory *d);
int inventory_call(const cc_inventory *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_fluid_storage { char name[64]; } cc_fluid_storage;
bool fluid_storage_find(cc_fluid_storage *out);
int fluid_storage_find_all(cc_fluid_storage *out, int max);
bool fluid_storage_wrap(cc_fluid_storage *out, const char *name);
const char *fluid_storage_name(const cc_fluid_storage *d);
int fluid_storage_call(const cc_fluid_storage *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_energy_storage { char name[64]; } cc_energy_storage;
bool energy_storage_find(cc_energy_storage *out);
int energy_storage_find_all(cc_energy_storage *out, int max);
bool energy_storage_wrap(cc_energy_storage *out, const char *name);
const char *energy_storage_name(const cc_energy_storage *d);
int energy_storage_call(const cc_energy_storage *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);

void monitor_write(const cc_monitor *d, const char *text);
void monitor_blit(const cc_monitor *d, const char *text, const char *text_colors, const char *background_colors);
void monitor_clear(const cc_monitor *d);
void monitor_clear_line(const cc_monitor *d);
void monitor_scroll(const cc_monitor *d, int lines);
void monitor_set_cursor_pos(const cc_monitor *d, int x, int y);
void monitor_get_cursor_pos(const cc_monitor *d, int *x, int *y);
void monitor_set_cursor_blink(const cc_monitor *d, bool on);
bool monitor_get_cursor_blink(const cc_monitor *d);
void monitor_get_size(const cc_monitor *d, int *width, int *height);
void monitor_set_text_color(const cc_monitor *d, int color);
int monitor_get_text_color(const cc_monitor *d);
void monitor_set_background_color(const cc_monitor *d, int color);
int monitor_get_background_color(const cc_monitor *d);
bool monitor_is_color(const cc_monitor *d);
void monitor_set_palette_color(const cc_monitor *d, int color, int rgb);
int monitor_get_palette_color(const cc_monitor *d, int color);
void monitor_write_at(const cc_monitor *d, int x, int y, const char *text, int text_color, int background_color);
#define monitor_set_text_colour monitor_set_text_color
#define monitor_get_text_colour monitor_get_text_color
#define monitor_set_background_colour monitor_set_background_color
#define monitor_get_background_colour monitor_get_background_color
#define monitor_is_colour monitor_is_color
#define monitor_set_palette_colour monitor_set_palette_color
#define monitor_get_palette_colour monitor_get_palette_color
void holoprojector_write(const cc_holoprojector *d, const char *text);
void holoprojector_blit(const cc_holoprojector *d, const char *text, const char *text_colors, const char *background_colors);
void holoprojector_clear(const cc_holoprojector *d);
void holoprojector_clear_line(const cc_holoprojector *d);
void holoprojector_scroll(const cc_holoprojector *d, int lines);
void holoprojector_set_cursor_pos(const cc_holoprojector *d, int x, int y);
void holoprojector_get_cursor_pos(const cc_holoprojector *d, int *x, int *y);
void holoprojector_set_cursor_blink(const cc_holoprojector *d, bool on);
bool holoprojector_get_cursor_blink(const cc_holoprojector *d);
void holoprojector_get_size(const cc_holoprojector *d, int *width, int *height);
void holoprojector_set_text_color(const cc_holoprojector *d, int color);
int holoprojector_get_text_color(const cc_holoprojector *d);
void holoprojector_set_background_color(const cc_holoprojector *d, int color);
int holoprojector_get_background_color(const cc_holoprojector *d);
bool holoprojector_is_color(const cc_holoprojector *d);
void holoprojector_set_palette_color(const cc_holoprojector *d, int color, int rgb);
int holoprojector_get_palette_color(const cc_holoprojector *d, int color);
void holoprojector_write_at(const cc_holoprojector *d, int x, int y, const char *text, int text_color, int background_color);
#define holoprojector_set_text_colour holoprojector_set_text_color
#define holoprojector_get_text_colour holoprojector_get_text_color
#define holoprojector_set_background_colour holoprojector_set_background_color
#define holoprojector_get_background_colour holoprojector_get_background_color
#define holoprojector_is_colour holoprojector_is_color
#define holoprojector_set_palette_colour holoprojector_set_palette_color
#define holoprojector_get_palette_colour holoprojector_get_palette_color
void monitor_set_text_scale(const cc_monitor *d, double scale);
double monitor_get_text_scale(const cc_monitor *d);
void holoprojector_set_size(const cc_holoprojector *d, int width, int height);
void holoprojector_set_scale(const cc_holoprojector *d, double scale);
double holoprojector_get_scale(const cc_holoprojector *d);
void holoprojector_set_opacity(const cc_holoprojector *d, double opacity);
double holoprojector_get_opacity(const cc_holoprojector *d);

bool printer_new_page(const cc_printer *d);
bool printer_end_page(const cc_printer *d);
void printer_write(const cc_printer *d, const char *text);
void printer_set_cursor_pos(const cc_printer *d, int x, int y);
void printer_get_cursor_pos(const cc_printer *d, int *x, int *y);
void printer_get_page_size(const cc_printer *d, int *width, int *height);
void printer_set_page_title(const cc_printer *d, const char *title);
int printer_get_ink_level(const cc_printer *d);
int printer_get_paper_level(const cc_printer *d);

bool speaker_play_note(const cc_speaker *d, const char *instrument, double volume, double pitch);
bool speaker_play_sound(const cc_speaker *d, const char *name, double volume, double pitch);
bool speaker_play_audio(const cc_speaker *d, const int *samples, int count, double volume);
void speaker_stop(const cc_speaker *d);

bool drive_is_disk_present(const cc_drive *d);
bool drive_get_disk_label(const cc_drive *d, char *buffer, size_t size);
void drive_set_disk_label(const cc_drive *d, const char *label);
bool drive_has_data(const cc_drive *d);
bool drive_get_mount_path(const cc_drive *d, char *buffer, size_t size);
bool drive_has_audio(const cc_drive *d);
bool drive_get_audio_title(const cc_drive *d, char *buffer, size_t size);
void drive_play_audio(const cc_drive *d);
void drive_stop_audio(const cc_drive *d);
void drive_eject_disk(const cc_drive *d);
int drive_get_disk_id(const cc_drive *d);

void modem_open(const cc_modem *d, int channel);
bool modem_is_open(const cc_modem *d, int channel);
void modem_close(const cc_modem *d, int channel);
void modem_close_all(const cc_modem *d);
void modem_transmit(const cc_modem *d, int channel, int reply_channel, const char *message);
void modem_transmit_value(const cc_modem *d, int channel, int reply_channel, cc_value message);
bool modem_is_wireless(const cc_modem *d);
int modem_get_names_remote(const cc_modem *d, char names[][64], int max);
bool modem_is_present_remote(const cc_modem *d, const char *name);
bool modem_get_type_remote(const cc_modem *d, const char *name, char *buffer, size_t size);
bool modem_has_type_remote(const cc_modem *d, const char *name, const char *type);
int modem_get_methods_remote(const cc_modem *d, const char *name, char methods[][64], int max);
int modem_call_remote(const cc_modem *d, const char *name, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
bool modem_get_name_local(const cc_modem *d, char *buffer, size_t size);

void redstone_relay_set_output(const cc_redstone_relay *d, const char *side, bool on);
bool redstone_relay_get_output(const cc_redstone_relay *d, const char *side);
bool redstone_relay_get_input(const cc_redstone_relay *d, const char *side);
void redstone_relay_set_analog_output(const cc_redstone_relay *d, const char *side, int strength);
int redstone_relay_get_analog_output(const cc_redstone_relay *d, const char *side);
int redstone_relay_get_analog_input(const cc_redstone_relay *d, const char *side);
void redstone_relay_set_bundled_output(const cc_redstone_relay *d, const char *side, int colors);
int redstone_relay_get_bundled_output(const cc_redstone_relay *d, const char *side);
int redstone_relay_get_bundled_input(const cc_redstone_relay *d, const char *side);
bool redstone_relay_test_bundled_input(const cc_redstone_relay *d, const char *side, int color);

void computer_turn_on(const cc_computer *d);
void computer_shutdown(const cc_computer *d);
void computer_reboot(const cc_computer *d);
int computer_get_id(const cc_computer *d);
bool computer_is_on(const cc_computer *d);
bool computer_get_label(const cc_computer *d, char *buffer, size_t size);

bool command_block_get_command(const cc_command_block *d, char *buffer, size_t size);
void command_block_set_command(const cc_command_block *d, const char *command);
bool command_block_run_command(const cc_command_block *d, char *error, size_t size);

bool quantum_relay_is_enabled(const cc_quantum_relay *d);
void quantum_relay_set_enabled(const cc_quantum_relay *d, bool on);
cc_value quantum_relay_get_stats(const cc_quantum_relay *d);

bool workbench_craft(const cc_workbench *d, int count, char *error, size_t size);

typedef struct cc_item {
    int slot;
    int count;
    char name[64];
    cc_value detail;
} cc_item;
int inventory_size(const cc_inventory *d);
int inventory_list(const cc_inventory *d, cc_item *items, int max);
bool inventory_get_item_detail(const cc_inventory *d, int slot, cc_item *item);
int inventory_get_item_limit(const cc_inventory *d, int slot);
int inventory_push_items(const cc_inventory *d, const char *to_name, int from_slot, int limit, int to_slot);
int inventory_pull_items(const cc_inventory *d, const char *from_name, int from_slot, int limit, int to_slot);

typedef struct cc_fluid {
    char name[64];
    int amount;
} cc_fluid;
int fluid_storage_tanks(const cc_fluid_storage *d, cc_fluid *fluids, int max);
int fluid_storage_push_fluid(const cc_fluid_storage *d, const char *to_name, int limit, const char *fluid_name);
int fluid_storage_pull_fluid(const cc_fluid_storage *d, const char *from_name, int limit, const char *fluid_name);

long long energy_storage_get_energy(const cc_energy_storage *d);
long long energy_storage_get_energy_capacity(const cc_energy_storage *d);

typedef struct cc_solar_panel { char name[64]; } cc_solar_panel;
bool solar_panel_find(cc_solar_panel *out);
int solar_panel_find_all(cc_solar_panel *out, int max);
bool solar_panel_wrap(cc_solar_panel *out, const char *name);
const char *solar_panel_name(const cc_solar_panel *d);
int solar_panel_call(const cc_solar_panel *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_capacitor { char name[64]; } cc_capacitor;
bool capacitor_find(cc_capacitor *out);
int capacitor_find_all(cc_capacitor *out, int max);
bool capacitor_wrap(cc_capacitor *out, const char *name);
const char *capacitor_name(const cc_capacitor *d);
int capacitor_call(const cc_capacitor *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_fusion_reactor { char name[64]; } cc_fusion_reactor;
bool fusion_reactor_find(cc_fusion_reactor *out);
int fusion_reactor_find_all(cc_fusion_reactor *out, int max);
bool fusion_reactor_wrap(cc_fusion_reactor *out, const char *name);
const char *fusion_reactor_name(const cc_fusion_reactor *d);
int fusion_reactor_call(const cc_fusion_reactor *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_quantum_processor { char name[64]; } cc_quantum_processor;
bool quantum_processor_find(cc_quantum_processor *out);
int quantum_processor_find_all(cc_quantum_processor *out, int max);
bool quantum_processor_wrap(cc_quantum_processor *out, const char *name);
const char *quantum_processor_name(const cc_quantum_processor *d);
int quantum_processor_call(const cc_quantum_processor *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_quantum_link { char name[64]; } cc_quantum_link;
bool quantum_link_find(cc_quantum_link *out);
int quantum_link_find_all(cc_quantum_link *out, int max);
bool quantum_link_wrap(cc_quantum_link *out, const char *name);
const char *quantum_link_name(const cc_quantum_link *d);
int quantum_link_call(const cc_quantum_link *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_particle_collider { char name[64]; } cc_particle_collider;
bool particle_collider_find(cc_particle_collider *out);
int particle_collider_find_all(cc_particle_collider *out, int max);
bool particle_collider_wrap(cc_particle_collider *out, const char *name);
const char *particle_collider_name(const cc_particle_collider *d);
int particle_collider_call(const cc_particle_collider *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_field_generator { char name[64]; } cc_field_generator;
bool field_generator_find(cc_field_generator *out);
int field_generator_find_all(cc_field_generator *out, int max);
bool field_generator_wrap(cc_field_generator *out, const char *name);
const char *field_generator_name(const cc_field_generator *d);
int field_generator_call(const cc_field_generator *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_ar_controller { char name[64]; } cc_ar_controller;
bool ar_controller_find(cc_ar_controller *out);
int ar_controller_find_all(cc_ar_controller *out, int max);
bool ar_controller_wrap(cc_ar_controller *out, const char *name);
const char *ar_controller_name(const cc_ar_controller *d);
int ar_controller_call(const cc_ar_controller *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);

int solar_panel_get_output(const cc_solar_panel *d);
int solar_panel_get_light(const cc_solar_panel *d);
bool solar_panel_can_see_sky(const cc_solar_panel *d);
long long solar_panel_get_energy(const cc_solar_panel *d);
long long solar_panel_get_energy_capacity(const cc_solar_panel *d);

typedef struct cc_capacitor_outputs {
    bool north, south, east, west, up, down;
} cc_capacitor_outputs;
long long capacitor_get_energy(const cc_capacitor *d);
long long capacitor_get_energy_capacity(const cc_capacitor *d);
double capacitor_get_fill(const cc_capacitor *d);
long long capacitor_get_input_rate(const cc_capacitor *d);
long long capacitor_get_output_rate(const cc_capacitor *d);
void capacitor_set_output(const cc_capacitor *d, const char *side, bool on);
bool capacitor_get_output(const cc_capacitor *d, const char *side);
void capacitor_get_outputs(const cc_capacitor *d, cc_capacitor_outputs *outputs);

bool fusion_reactor_ignite(const cc_fusion_reactor *d, char *error, size_t size);
void fusion_reactor_scram(const cc_fusion_reactor *d);
bool fusion_reactor_is_ignited(const cc_fusion_reactor *d);
double fusion_reactor_get_temperature(const cc_fusion_reactor *d);
double fusion_reactor_get_density(const cc_fusion_reactor *d);
double fusion_reactor_get_field_strength(const cc_fusion_reactor *d);
double fusion_reactor_get_field_target(const cc_fusion_reactor *d);
void fusion_reactor_set_field_strength(const cc_fusion_reactor *d, double value);
double fusion_reactor_get_required_field(const cc_fusion_reactor *d);
double fusion_reactor_get_stability(const cc_fusion_reactor *d);
double fusion_reactor_get_heating(const cc_fusion_reactor *d);
void fusion_reactor_set_heating(const cc_fusion_reactor *d, double value);
double fusion_reactor_get_injection_rate(const cc_fusion_reactor *d);
void fusion_reactor_set_injection_rate(const cc_fusion_reactor *d, double value);
double fusion_reactor_get_reaction_rate(const cc_fusion_reactor *d);
double fusion_reactor_get_power_output(const cc_fusion_reactor *d);
double fusion_reactor_get_net_output(const cc_fusion_reactor *d);
long long fusion_reactor_get_energy(const cc_fusion_reactor *d);
long long fusion_reactor_get_energy_capacity(const cc_fusion_reactor *d);
long long fusion_reactor_get_fuel(const cc_fusion_reactor *d);
int fusion_reactor_get_coils(const cc_fusion_reactor *d);

typedef struct cc_amplitude {
    double re, im;
} cc_amplitude;
typedef struct cc_circuit_result {
    int gates;
    int count;
    char measurements[64][16];
} cc_circuit_result;
void quantum_processor_reset(const cc_quantum_processor *d, int qubits);
int quantum_processor_get_qubits(const cc_quantum_processor *d);
void quantum_processor_h(const cc_quantum_processor *d, int qubit);
void quantum_processor_x(const cc_quantum_processor *d, int qubit);
void quantum_processor_y(const cc_quantum_processor *d, int qubit);
void quantum_processor_z(const cc_quantum_processor *d, int qubit);
void quantum_processor_s(const cc_quantum_processor *d, int qubit);
void quantum_processor_t(const cc_quantum_processor *d, int qubit);
void quantum_processor_rx(const cc_quantum_processor *d, int qubit, double angle);
void quantum_processor_ry(const cc_quantum_processor *d, int qubit, double angle);
void quantum_processor_rz(const cc_quantum_processor *d, int qubit, double angle);
void quantum_processor_cnot(const cc_quantum_processor *d, int control, int target);
void quantum_processor_cz(const cc_quantum_processor *d, int a, int b);
void quantum_processor_swap(const cc_quantum_processor *d, int a, int b);
void quantum_processor_toffoli(const cc_quantum_processor *d, int a, int b, int target);
int quantum_processor_measure(const cc_quantum_processor *d, int qubit);
bool quantum_processor_measure_all(const cc_quantum_processor *d, char *bits, size_t size);
double quantum_processor_get_probability(const cc_quantum_processor *d, int qubit);
int quantum_processor_get_probabilities(const cc_quantum_processor *d, double *probabilities, int max);
int quantum_processor_get_amplitudes(const cc_quantum_processor *d, cc_amplitude *amplitudes, int max);
void quantum_processor_run(const cc_quantum_processor *d, const char *circuit, cc_circuit_result *result);
int quantum_processor_random(const cc_quantum_processor *d, int bits);
long long quantum_processor_get_energy(const cc_quantum_processor *d);
long long quantum_processor_get_energy_capacity(const cc_quantum_processor *d);

typedef struct cc_partner {
    int x, y, z;
    char dimension[64];
} cc_partner;
bool quantum_link_is_linked(const cc_quantum_link *d);
bool quantum_link_get_partner(const cc_quantum_link *d, cc_partner *partner);
bool quantum_link_send(const cc_quantum_link *d, const char *message);
bool quantum_link_send_value(const cc_quantum_link *d, cc_value message);
int quantum_link_transfer_items(const cc_quantum_link *d, int limit, char *error, size_t size);
long long quantum_link_transfer_energy(const cc_quantum_link *d, long long amount);
int quantum_link_get_items(const cc_quantum_link *d, cc_item *items, int max);
long long quantum_link_get_energy(const cc_quantum_link *d);
long long quantum_link_get_energy_capacity(const cc_quantum_link *d);

bool particle_collider_is_ring_complete(const cc_particle_collider *d, char *problem, size_t size);
int particle_collider_get_ring_length(const cc_particle_collider *d);
double particle_collider_get_max_energy(const cc_particle_collider *d);
double particle_collider_get_beam_energy(const cc_particle_collider *d);
void particle_collider_set_beam_energy(const cc_particle_collider *d, double tev);
long long particle_collider_get_collision_cost(const cc_particle_collider *d);
bool particle_collider_is_busy(const cc_particle_collider *d);
bool particle_collider_collide(const cc_particle_collider *d, char *error, size_t size);
bool particle_collider_get_last_collision(const cc_particle_collider *d, cc_collision *collision);
long long particle_collider_get_energy(const cc_particle_collider *d);
long long particle_collider_get_energy_capacity(const cc_particle_collider *d);

typedef struct cc_entity {
    double x, y, z, distance;
    char name[64];
    char type[64];
} cc_entity;
void field_generator_set_mode(const cc_field_generator *d, const char *mode);
bool field_generator_get_mode(const cc_field_generator *d, char *buffer, size_t size);
void field_generator_set_radius(const cc_field_generator *d, int blocks);
int field_generator_get_radius(const cc_field_generator *d);
void field_generator_set_strength(const cc_field_generator *d, double value);
double field_generator_get_strength(const cc_field_generator *d);
void field_generator_set_targets(const cc_field_generator *d, bool items, bool mobs, bool players);
void field_generator_get_targets(const cc_field_generator *d, bool *items, bool *mobs, bool *players);
bool field_generator_is_active(const cc_field_generator *d);
long long field_generator_get_cost(const cc_field_generator *d);
int field_generator_get_entities(const cc_field_generator *d, cc_entity *entities, int max);
long long field_generator_get_energy(const cc_field_generator *d);
long long field_generator_get_energy_capacity(const cc_field_generator *d);

void ar_controller_clear(const cc_ar_controller *d);
int ar_controller_add_text(const cc_ar_controller *d, double x, double y, const char *text, int colour, double scale);
int ar_controller_add_rect(const cc_ar_controller *d, double x, double y, double width, double height, int colour, double alpha);
int ar_controller_add_line(const cc_ar_controller *d, double x1, double y1, double x2, double y2, int colour);
int ar_controller_add_bar(const cc_ar_controller *d, double x, double y, double width, double height, double value, int colour, int background);
void ar_controller_set_text(const cc_ar_controller *d, int id, const char *text);
void ar_controller_set_value(const cc_ar_controller *d, int id, double value);
void ar_controller_set_colour(const cc_ar_controller *d, int id, int colour);
#define ar_controller_set_color ar_controller_set_colour
void ar_controller_move(const cc_ar_controller *d, int id, double x, double y);
bool ar_controller_remove(const cc_ar_controller *d, int id);
void ar_controller_set_visible(const cc_ar_controller *d, bool on);
bool ar_controller_is_visible(const cc_ar_controller *d);
int ar_controller_get_players(const cc_ar_controller *d, char names[][64], int max);
void ar_controller_get_size(const cc_ar_controller *d, int *width, int *height);
int ar_controller_get_element_count(const cc_ar_controller *d);

typedef struct cc_boiler { char name[64]; } cc_boiler;
bool boiler_find(cc_boiler *out);
int boiler_find_all(cc_boiler *out, int max);
bool boiler_wrap(cc_boiler *out, const char *name);
const char *boiler_name(const cc_boiler *d);
int boiler_call(const cc_boiler *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_steam_turbine { char name[64]; } cc_steam_turbine;
bool steam_turbine_find(cc_steam_turbine *out);
int steam_turbine_find_all(cc_steam_turbine *out, int max);
bool steam_turbine_wrap(cc_steam_turbine *out, const char *name);
const char *steam_turbine_name(const cc_steam_turbine *d);
int steam_turbine_call(const cc_steam_turbine *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_wind_turbine { char name[64]; } cc_wind_turbine;
bool wind_turbine_find(cc_wind_turbine *out);
int wind_turbine_find_all(cc_wind_turbine *out, int max);
bool wind_turbine_wrap(cc_wind_turbine *out, const char *name);
const char *wind_turbine_name(const cc_wind_turbine *d);
int wind_turbine_call(const cc_wind_turbine *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_hydro_turbine { char name[64]; } cc_hydro_turbine;
bool hydro_turbine_find(cc_hydro_turbine *out);
int hydro_turbine_find_all(cc_hydro_turbine *out, int max);
bool hydro_turbine_wrap(cc_hydro_turbine *out, const char *name);
const char *hydro_turbine_name(const cc_hydro_turbine *d);
int hydro_turbine_call(const cc_hydro_turbine *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_fission_reactor { char name[64]; } cc_fission_reactor;
bool fission_reactor_find(cc_fission_reactor *out);
int fission_reactor_find_all(cc_fission_reactor *out, int max);
bool fission_reactor_wrap(cc_fission_reactor *out, const char *name);
const char *fission_reactor_name(const cc_fission_reactor *d);
int fission_reactor_call(const cc_fission_reactor *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_rtg { char name[64]; } cc_rtg;
bool rtg_find(cc_rtg *out);
int rtg_find_all(cc_rtg *out, int max);
bool rtg_wrap(cc_rtg *out, const char *name);
const char *rtg_name(const cc_rtg *d);
int rtg_call(const cc_rtg *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_battery_bank { char name[64]; } cc_battery_bank;
bool battery_bank_find(cc_battery_bank *out);
int battery_bank_find_all(cc_battery_bank *out, int max);
bool battery_bank_wrap(cc_battery_bank *out, const char *name);
const char *battery_bank_name(const cc_battery_bank *d);
int battery_bank_call(const cc_battery_bank *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_grid_interface { char name[64]; } cc_grid_interface;
bool grid_interface_find(cc_grid_interface *out);
int grid_interface_find_all(cc_grid_interface *out, int max);
bool grid_interface_wrap(cc_grid_interface *out, const char *name);
const char *grid_interface_name(const cc_grid_interface *d);
int grid_interface_call(const cc_grid_interface *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_lamp { char name[64]; } cc_lamp;
bool lamp_find(cc_lamp *out);
int lamp_find_all(cc_lamp *out, int max);
bool lamp_wrap(cc_lamp *out, const char *name);
const char *lamp_name(const cc_lamp *d);
int lamp_call(const cc_lamp *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_machine { char name[64]; } cc_machine;
bool machine_find(cc_machine *out);
int machine_find_all(cc_machine *out, int max);
bool machine_wrap(cc_machine *out, const char *name);
const char *machine_name(const cc_machine *d);
int machine_call(const cc_machine *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);
typedef struct cc_centrifuge { char name[64]; } cc_centrifuge;
bool centrifuge_find(cc_centrifuge *out);
int centrifuge_find_all(cc_centrifuge *out, int max);
bool centrifuge_wrap(cc_centrifuge *out, const char *name);
const char *centrifuge_name(const cc_centrifuge *d);
int centrifuge_call(const cc_centrifuge *d, const char *method, int argc, const cc_value *argv, cc_value *results, int max_results);

double boiler_get_temperature(const cc_boiler *d);
int boiler_get_steam_rate(const cc_boiler *d);
double boiler_get_burn_rate(const cc_boiler *d);
void boiler_set_burn_rate(const cc_boiler *d, double rate);
int boiler_get_water_sources(const cc_boiler *d);
int boiler_get_lava_sources(const cc_boiler *d);
bool boiler_get_fuel(const cc_boiler *d, cc_item *fuel);
int boiler_get_burn_time(const cc_boiler *d);

double steam_turbine_get_rotor_speed(const cc_steam_turbine *d);
int steam_turbine_get_steam_rate(const cc_steam_turbine *d);
double steam_turbine_get_valve(const cc_steam_turbine *d);
void steam_turbine_set_valve(const cc_steam_turbine *d, double value);
double steam_turbine_get_load(const cc_steam_turbine *d);
void steam_turbine_set_load(const cc_steam_turbine *d, double value);
double steam_turbine_get_efficiency(const cc_steam_turbine *d);
long long steam_turbine_get_output(const cc_steam_turbine *d);
bool steam_turbine_is_tripped(const cc_steam_turbine *d);
bool steam_turbine_reset(const cc_steam_turbine *d);
long long steam_turbine_get_energy(const cc_steam_turbine *d);
long long steam_turbine_get_energy_capacity(const cc_steam_turbine *d);

double wind_turbine_get_wind_speed(const cc_wind_turbine *d);
double wind_turbine_get_rotor_speed(const cc_wind_turbine *d);
double wind_turbine_get_pitch(const cc_wind_turbine *d);
void wind_turbine_set_pitch(const cc_wind_turbine *d, double degrees);
bool wind_turbine_get_brake(const cc_wind_turbine *d);
void wind_turbine_set_brake(const cc_wind_turbine *d, bool on);
long long wind_turbine_get_output(const cc_wind_turbine *d);
double wind_turbine_get_damage(const cc_wind_turbine *d);
bool wind_turbine_is_broken(const cc_wind_turbine *d);
double wind_turbine_get_obstruction(const cc_wind_turbine *d);
double wind_turbine_get_blade_length(const cc_wind_turbine *d);
double wind_turbine_get_rated_speed(const cc_wind_turbine *d);
long long wind_turbine_get_rated_power(const cc_wind_turbine *d);
long long wind_turbine_get_energy(const cc_wind_turbine *d);
long long wind_turbine_get_energy_capacity(const cc_wind_turbine *d);

int hydro_turbine_get_flow(const cc_hydro_turbine *d);
double hydro_turbine_get_gate(const cc_hydro_turbine *d);
void hydro_turbine_set_gate(const cc_hydro_turbine *d, double value);
long long hydro_turbine_get_output(const cc_hydro_turbine *d);
long long hydro_turbine_get_energy(const cc_hydro_turbine *d);
long long hydro_turbine_get_energy_capacity(const cc_hydro_turbine *d);

typedef struct cc_fuel_rod {
    int slot;
    double burnup;
} cc_fuel_rod;
double fission_reactor_get_control_rods(const cc_fission_reactor *d);
void fission_reactor_set_control_rods(const cc_fission_reactor *d, double value);
void fission_reactor_scram(const cc_fission_reactor *d);
double fission_reactor_get_power(const cc_fission_reactor *d);
double fission_reactor_get_reactivity(const cc_fission_reactor *d);
double fission_reactor_get_temperature(const cc_fission_reactor *d);
double fission_reactor_get_max_temperature(const cc_fission_reactor *d);
int fission_reactor_get_steam_rate(const cc_fission_reactor *d);
double fission_reactor_get_xenon(const cc_fission_reactor *d);
int fission_reactor_get_fuel_rods(const cc_fission_reactor *d);
int fission_reactor_get_fuel(const cc_fission_reactor *d, cc_fuel_rod *rods, int max);
int fission_reactor_get_coolant(const cc_fission_reactor *d);
int fission_reactor_get_moderators(const cc_fission_reactor *d);
double fission_reactor_get_shielding(const cc_fission_reactor *d);
double fission_reactor_get_radiation(const cc_fission_reactor *d);

long long rtg_get_output(const cc_rtg *d);
int rtg_get_fuel_rods(const cc_rtg *d);
double rtg_get_fuel_left(const cc_rtg *d);
long long rtg_get_energy(const cc_rtg *d);
long long rtg_get_energy_capacity(const cc_rtg *d);

long long battery_bank_get_energy(const cc_battery_bank *d);
long long battery_bank_get_energy_capacity(const cc_battery_bank *d);
double battery_bank_get_fill(const cc_battery_bank *d);
long long battery_bank_get_input_rate(const cc_battery_bank *d);
long long battery_bank_get_output_rate(const cc_battery_bank *d);
bool battery_bank_get_mode(const cc_battery_bank *d, char *buffer, size_t size);
void battery_bank_set_mode(const cc_battery_bank *d, const char *mode);

typedef struct cc_grid_device {
    char name[64];
    char type[64];
} cc_grid_device;
int grid_interface_get_devices(const cc_grid_interface *d, cc_grid_device *devices, int max);
long long grid_interface_get_supply(const cc_grid_interface *d);
long long grid_interface_get_demand(const cc_grid_interface *d);
long long grid_interface_get_transfer(const cc_grid_interface *d);
long long grid_interface_get_stored(const cc_grid_interface *d);
long long grid_interface_get_storage_capacity(const cc_grid_interface *d);
long long grid_interface_get_limit(const cc_grid_interface *d);
bool grid_interface_is_powered(const cc_grid_interface *d);
int grid_interface_get_cable_count(const cc_grid_interface *d);

void lamp_set_on(const cc_lamp *d, bool on);
bool lamp_is_on(const cc_lamp *d);
void lamp_set_brightness(const cc_lamp *d, int level);
int lamp_get_brightness(const cc_lamp *d);
void lamp_set_colour(const cc_lamp *d, int rgb);
int lamp_get_colour(const cc_lamp *d);
#define lamp_set_color lamp_set_colour
#define lamp_get_color lamp_get_colour
bool lamp_is_powered(const cc_lamp *d);
bool lamp_is_lit(const cc_lamp *d);
bool lamp_get_kind(const cc_lamp *d, char *buffer, size_t size);
long long lamp_get_power_use(const cc_lamp *d);

typedef struct cc_recipe {
    long long energy;
    int time;
    int input_count;
    cc_item output;
    cc_item inputs[8];
} cc_recipe;
bool machine_start(const cc_machine *d, int count, char *reason, size_t size);
void machine_stop(const cc_machine *d);
bool machine_is_running(const cc_machine *d);
int machine_get_remaining(const cc_machine *d);
double machine_get_progress(const cc_machine *d);
bool machine_get_recipe(const cc_machine *d, cc_recipe *recipe);
int machine_get_items(const cc_machine *d, cc_item *items, int max);
int machine_get_made(const cc_machine *d);
long long machine_get_energy_use(const cc_machine *d);
long long machine_get_energy(const cc_machine *d);
long long machine_get_energy_capacity(const cc_machine *d);
bool centrifuge_start(const cc_centrifuge *d, int count, char *reason, size_t size);
void centrifuge_stop(const cc_centrifuge *d);
bool centrifuge_is_running(const cc_centrifuge *d);
int centrifuge_get_remaining(const cc_centrifuge *d);
double centrifuge_get_progress(const cc_centrifuge *d);
bool centrifuge_get_recipe(const cc_centrifuge *d, cc_recipe *recipe);
int centrifuge_get_items(const cc_centrifuge *d, cc_item *items, int max);
int centrifuge_get_made(const cc_centrifuge *d);
long long centrifuge_get_energy_use(const cc_centrifuge *d);
long long centrifuge_get_energy(const cc_centrifuge *d);
long long centrifuge_get_energy_capacity(const cc_centrifuge *d);

void centrifuge_set_speed(const cc_centrifuge *d, double rpm);
double centrifuge_get_speed(const cc_centrifuge *d);
double centrifuge_get_target_speed(const cc_centrifuge *d);
double centrifuge_get_vibration(const cc_centrifuge *d);
bool centrifuge_is_crashed(const cc_centrifuge *d);
bool centrifuge_repair(const cc_centrifuge *d, char *reason, size_t size);

bool commands_exec(const char *command, char *output, size_t size);
int commands_exec_async(const char *command);
int commands_list(char names[][64], int max);
void commands_get_block_position(int *x, int *y, int *z);
cc_value commands_get_block_info(int x, int y, int z);
cc_value commands_get_block_infos(int x1, int y1, int z1, int x2, int y2, int z2);

bool pocket_equip_back(char *error, size_t size);
bool pocket_unequip_back(char *error, size_t size);

bool clipboard_set(const char *text);

bool disk_is_present(const char *name);
bool disk_get_label(const char *name, char *buffer, size_t size);
void disk_set_label(const char *name, const char *label);
bool disk_has_data(const char *name);
bool disk_get_mount_path(const char *name, char *buffer, size_t size);
bool disk_has_audio(const char *name);
bool disk_get_audio_title(const char *name, char *buffer, size_t size);
void disk_play_audio(const char *name);
void disk_stop_audio(const char *name);
void disk_eject(const char *name);
int disk_get_id(const char *name);

#ifdef __cplusplus
}
#endif
#endif
