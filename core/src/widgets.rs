//! Confirmed widget preferences and a bounded picker/configuration transaction.
use serde::{Deserialize, Serialize};
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct Widget {
    pub id: i32,
    pub width: u8,
    pub height: u16,
    #[serde(default)]
    pub light_background: bool,
    #[serde(default)]
    pub high_contrast: bool,
}
#[derive(Debug, Clone, Copy, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum Size {
    Small,
    Wide,
    Tall,
}
#[derive(Default)]
pub struct Flow {
    pending: Option<(i32, bool)>,
}
#[derive(Debug, PartialEq, Eq)]
pub enum Effect {
    Configure(i32),
    Commit(i32),
    Discard(i32),
}
impl Flow {
    pub fn snapshot(&self) -> Option<(i32, bool)> {
        self.pending
    }
    pub fn restore(
        &mut self,
        pending: (i32, bool),
        owned: &[i32],
        confirmed: &[Widget],
    ) -> Result<(), &'static str> {
        // A live transaction is newer than Android's last saved instance state.
        if self.pending.is_some() {
            return Ok(());
        }
        if pending.0 <= 0
            || owned.len() > 1024
            || !owned.contains(&pending.0)
            || confirmed.len() >= 8
            || confirmed.iter().any(|widget| widget.id == pending.0)
        {
            return Err("The pending widget is no longer available. Add it again.");
        }
        self.pending = Some(pending);
        Ok(())
    }
    pub fn pending(&self) -> Option<i32> {
        self.pending.map(|(id, _)| id)
    }
    pub fn begin(&mut self, id: i32) -> Result<(), &'static str> {
        if id <= 0 || self.pending.is_some() {
            return Err("Finish the current widget choice first.");
        }
        self.pending = Some((id, false));
        Ok(())
    }
    pub fn result(
        &mut self,
        id: i32,
        configuration: bool,
        accepted: bool,
        needs_configuration: bool,
    ) -> Result<Effect, &'static str> {
        if self.pending != Some((id, configuration)) {
            return Err("This widget result is no longer current.");
        }
        if !accepted {
            self.pending = None;
            return Ok(Effect::Discard(id));
        }
        if !configuration && needs_configuration {
            self.pending = Some((id, true));
            return Ok(Effect::Configure(id));
        }
        self.pending = None;
        Ok(Effect::Commit(id))
    }
}
pub fn validate(widgets: &[Widget]) -> bool {
    let mut ids = std::collections::BTreeSet::new();
    widgets.len() <= 8
        && widgets.iter().all(|w| {
            w.id > 0
                && ids.insert(w.id)
                && (1..=2).contains(&w.width)
                && (80..=640).contains(&w.height)
        })
}
impl crate::storage::Preferences {
    pub fn add_widget(&mut self, id: i32) -> Result<(), &'static str> {
        if self.widgets.len() >= 8 {
            return Err("Eight widgets is the limit. Remove one before adding another.");
        }
        if id <= 0 || self.widgets.iter().any(|w| w.id == id) {
            return Err("Widget is already present or unavailable.");
        }
        self.widgets.push(Widget {
            id,
            width: 2,
            height: 160,
            light_background: false,
            high_contrast: false,
        });
        Ok(())
    }
    pub(crate) fn widget_mut(&mut self, id: i32) -> Result<&mut Widget, &'static str> {
        self.widgets
            .iter_mut()
            .find(|w| w.id == id)
            .ok_or("Widget is no longer present.")
    }
    pub fn resize_widget(&mut self, id: i32, size: Size) -> Result<(), &'static str> {
        let widget = self.widget_mut(id)?;
        (widget.width, widget.height) = match size {
            Size::Small => (1, 160),
            Size::Wide => (2, 160),
            Size::Tall => (2, 320),
        };
        Ok(())
    }
    pub fn move_widget(&mut self, id: i32, direction: i8) -> Result<(), &'static str> {
        let from = self
            .widgets
            .iter()
            .position(|w| w.id == id)
            .ok_or("Widget is no longer present.")?;
        let to = match direction {
            -1 => from.checked_sub(1),
            1 => from.checked_add(1),
            _ => None,
        }
        .filter(|n| *n < self.widgets.len())
        .ok_or("Widget cannot move further.")?;
        self.widgets.swap(from, to);
        Ok(())
    }
    pub fn remove_widget(&mut self, id: i32) -> Result<(), &'static str> {
        let position = self
            .widgets
            .iter()
            .position(|w| w.id == id)
            .ok_or("Widget is no longer present.")?;
        self.widgets.remove(position);
        Ok(())
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn pending_widget_round_trip_preserves_stage_and_requires_matching_result() {
        for configuration in [false, true] {
            let mut original = Flow::default();
            original.begin(12).unwrap();
            if configuration {
                original.result(12, false, true, true).unwrap();
            }
            let encoded = serde_json::to_vec(&original.snapshot()).unwrap();
            let pending = serde_json::from_slice::<Option<(i32, bool)>>(&encoded)
                .unwrap()
                .unwrap();
            for accepted in [false, true] {
                let mut restored = Flow::default();
                restored.restore(pending, &[12, 13], &[]).unwrap();
                assert_eq!(restored.snapshot(), original.snapshot());
                assert!(restored.result(13, configuration, accepted, false).is_err());
                assert!(restored
                    .result(12, !configuration, accepted, false)
                    .is_err());
                assert_eq!(
                    restored.result(12, configuration, accepted, false).unwrap(),
                    if accepted {
                        Effect::Commit(12)
                    } else {
                        Effect::Discard(12)
                    }
                );
                assert!(restored.snapshot().is_none());
                assert!(restored.result(12, configuration, accepted, false).is_err());
            }
        }
    }
    #[test]
    fn restored_widget_must_be_uncommitted_owned_and_within_capacity() {
        let widget = Widget {
            id: 12,
            width: 2,
            height: 160,
            light_background: false,
            high_contrast: false,
        };
        for (pending, owned, confirmed) in [
            ((0, true), vec![0], vec![]),
            ((-1, false), vec![-1], vec![]),
            ((12, true), vec![13], vec![]),
            ((12, false), vec![12; 1025], vec![]),
            ((12, true), vec![12], vec![widget.clone()]),
            (
                (13, true),
                vec![13],
                (1..=8)
                    .map(|id| Widget {
                        id,
                        ..widget.clone()
                    })
                    .collect(),
            ),
        ] {
            let mut flow = Flow::default();
            assert!(flow.restore(pending, &owned, &confirmed).is_err());
            assert!(flow.snapshot().is_none());
        }
        let owned: Vec<i32> = (1..=1024).collect();
        let confirmed: Vec<Widget> = (1..=7)
            .map(|id| Widget {
                id,
                ..widget.clone()
            })
            .collect();
        let mut flow = Flow::default();
        flow.restore((12, true), &owned, &confirmed).unwrap();
        assert_eq!(flow.snapshot(), Some((12, true)));
        assert_eq!(
            flow.result(12, true, true, false).unwrap(),
            Effect::Commit(12)
        );
    }
    #[test]
    fn live_widget_transaction_is_newer_than_saved_state() {
        let mut flow = Flow::default();
        flow.begin(12).unwrap();
        flow.result(12, false, true, true).unwrap();
        flow.restore((12, false), &[12], &[]).unwrap();
        assert_eq!(flow.snapshot(), Some((12, true)));
        flow.restore((13, false), &[12, 13], &[]).unwrap();
        assert_eq!(
            flow.result(12, true, true, false).unwrap(),
            Effect::Commit(12)
        );
    }
    #[test]
    fn widgets_commit_only_after_expected_picker_and_configuration() {
        let mut flow = Flow::default();
        flow.begin(12).unwrap();
        assert!(flow.begin(13).is_err());
        assert!(flow.result(13, false, true, false).is_err());
        assert_eq!(
            flow.result(12, false, true, true).unwrap(),
            Effect::Configure(12)
        );
        assert!(flow.result(12, false, true, false).is_err());
        assert_eq!(
            flow.result(12, true, false, false).unwrap(),
            Effect::Discard(12)
        );
        flow.begin(14).unwrap();
        assert_eq!(
            flow.result(14, false, true, false).unwrap(),
            Effect::Commit(14)
        );
        assert_eq!(flow.pending(), None);
    }
    #[test]
    fn widget_edits_are_bounded_and_serialized() {
        let mut p = crate::storage::Preferences::default();
        p.add_widget(1).unwrap();
        p.add_widget(2).unwrap();
        let legacy: Widget = serde_json::from_str(r#"{"id":1,"width":2,"height":160}"#).unwrap();
        assert_eq!(legacy, p.widgets[0]);
        p.widget_mut(1).unwrap().light_background = true;
        p.resize_widget(1, Size::Tall).unwrap();
        p.move_widget(1, 1).unwrap();
        assert_eq!(
            p.widgets[1],
            Widget {
                id: 1,
                width: 2,
                height: 320,
                light_background: true,
                high_contrast: false,
            }
        );
        assert!(p.move_widget(1, 1).is_err());
        assert!(p.add_widget(1).is_err());
        p.remove_widget(2).unwrap();
        let restored: crate::storage::Preferences =
            serde_json::from_slice(&serde_json::to_vec(&p).unwrap()).unwrap();
        assert_eq!(p.widgets, restored.widgets);
        for id in 3..10 {
            p.add_widget(id).unwrap();
        }
        assert!(p.add_widget(10).is_err());
        assert!(validate(&p.widgets));
        p.widgets[0].height = 0;
        assert!(!validate(&p.widgets));
    }
}
